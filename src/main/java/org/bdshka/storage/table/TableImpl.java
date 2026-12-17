package org.bdshka.storage.table;

import java.util.Comparator;
import java.util.Map;
import java.util.Objects;

import org.bdshka.storage.Cursor;
import org.bdshka.storage.Record;
import org.bdshka.storage.RowCursor;
import org.bdshka.storage.Schema;
import org.bdshka.storage.btree.BTree;

// Таблица на страницах фиксированного размера с индексами в B-деревьях.
public final class TableImpl implements Table {

    public static final int DEFAULT_PAGE_SIZE = 8192;
    public static final int MIN_PAGE_SIZE = Page.MIN_PAGE_SIZE;

    private static final int BTREE_DEGREE = 8;

    private final String name;
    private final Schema schema;
    private final RecordCodec codec;
    private final boolean hasPrimaryKey;
    private final int pageSize;
    private final PageStore pageStore;
    private final BTree<Long, Page> pages;
    private final BTree<Key, RowId> primaryIndex;

    private long nextPageId = 1;
    private long rowCount;
    private Page lastPage;
    private boolean dropped;

    public TableImpl(String name, Schema schema) {
        this(name, schema, DEFAULT_PAGE_SIZE, null);
    }

    public TableImpl(String name, Schema schema, int pageSize) {
        this(name, schema, pageSize, null);
    }

    public TableImpl(String name, Schema schema, int pageSize, PageStore pageStore) {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("Table name must not be blank");
        }
        this.name = name;
        this.schema = Objects.requireNonNull(schema, "schema");
        if (pageSize < Page.MIN_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size is too small: " + pageSize);
        }

        this.pageSize = pageSize;
        this.codec = new RecordCodec(schema);
        this.hasPrimaryKey = !schema.getPrimaryKeyIndexes().isEmpty();
        this.pageStore = pageStore;
        this.pages = new BTree<>(BTREE_DEGREE, Comparator.comparingLong(Long::longValue));
        this.primaryIndex = new BTree<>(BTREE_DEGREE, Comparator.naturalOrder());
        loadPages();
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Schema getSchema() {
        return schema;
    }

    @Override
    public RowCursor scan() {
        return new TableCursor(pages.valueIterator(), codec);
    }

    @Override
    public Cursor lookup(Key key) {
        Objects.requireNonNull(key, "key");
        RowId rowId = primaryIndex.get(key);
        if (rowId == null) {
            return new SingleRecordCursor(null);
        }

        Page page = pages.get(rowId.pageId());
        if (page == null) {
            return new SingleRecordCursor(null);
        }

        byte[] row = page.read(rowId.slot());
        Record record = row == null ? null : codec.decode(row, 0, row.length);
        return new SingleRecordCursor(record);
    }

    @Override
    public RowId findRowId(Key key) {
        Objects.requireNonNull(key, "key");
        return primaryIndex.get(key);
    }

    @Override
    public synchronized RowId insert(Record data) {
        ensureActive();
        Objects.requireNonNull(data, "data");
        Object[] values = codec.normalize(data);
        Key key = null;
        if (hasPrimaryKey) {
            key = codec.keyOf(values);
            if (primaryIndex.containsKey(key)) {
                throw new IllegalArgumentException("Duplicate primary key: " + key);
            }
        }

        byte[] row = codec.encode(values);
        RowId rowId = appendRow(row);
        if (hasPrimaryKey) {
            primaryIndex.put(key, rowId);
        }
        rowCount++;
        return rowId;
    }

    @Override
    public synchronized void update(RowId rowId, Record data) {
        ensureActive();
        Objects.requireNonNull(rowId, "rowId");
        Objects.requireNonNull(data, "data");

        Page page = requirePage(rowId);
        byte[] oldRow = page.read(rowId.slot());
        if (oldRow == null) {
            throw new IllegalArgumentException("Row does not exist: " + rowId);
        }

        Key oldKey = null;
        Key newKey = null;
        boolean keyChanged = false;
        Object[] newValues = codec.normalize(data);
        if (hasPrimaryKey) {
            oldKey = codec.keyOf(codec.decodeValues(oldRow, 0, oldRow.length));
            newKey = codec.keyOf(newValues);
            keyChanged = newKey.compareTo(oldKey) != 0;

            if (keyChanged) {
                RowId existing = primaryIndex.get(newKey);
                if (existing != null && !existing.equals(rowId)) {
                    throw new IllegalArgumentException("Duplicate primary key: " + newKey);
                }
            }
        }

        byte[] newRow = codec.encode(newValues);
        page.update(rowId.slot(), newRow);
        persist(page);

        if (hasPrimaryKey && keyChanged) {
            RowId indexed = primaryIndex.get(oldKey);
            if (rowId.equals(indexed)) {
                primaryIndex.remove(oldKey);
            }
            primaryIndex.put(newKey, rowId);
        }
    }

    @Override
    public synchronized void delete(RowId rowId) {
        ensureActive();
        Objects.requireNonNull(rowId, "rowId");

        Page page = pages.get(rowId.pageId());
        if (page == null) {
            return;
        }
        byte[] row = page.read(rowId.slot());
        if (row == null) {
            return;
        }

        Key key = null;
        if (hasPrimaryKey) {
            key = codec.keyOf(codec.decodeValues(row, 0, row.length));
        }
        if (page.delete(rowId.slot())) {
            if (hasPrimaryKey) {
                RowId indexed = primaryIndex.get(key);
                if (rowId.equals(indexed)) {
                    primaryIndex.remove(key);
                }
            }
            rowCount--;
            persist(page);
        }
    }

    public synchronized void invalidate() {
        dropped = true;
    }

    // Количество строк, которые сейчас хранятся в таблице.
    public long size() {
        return rowCount;
    }

    // Количество выделенных страниц, включая страницы, все строки которых удалены.
    public int pageCount() {
        return pages.size();
    }

    private RowId appendRow(byte[] row) {
        int slot;
        Page page = lastPage;

        if (page != null) {
            slot = page.insert(row);
            if (slot >= 0) {
                persist(page);
                return new RowId(page.id(), slot);
            }
        }

        page = new Page(nextPageId++, pageSize);
        slot = page.insert(row);
        if (slot < 0) {
            throw new IllegalArgumentException(
                    "Row does not fit into an empty page of size " + pageSize);
        }
        pages.put(page.id(), page);
        persist(page);
        lastPage = page;
        return new RowId(page.id(), slot);
    }

    private void loadPages() {
        if (pageStore == null) {
            return;
        }

        Map<Long, byte[]> storedPages = pageStore.loadAll();
        long maxPageId = 0;
        for (Map.Entry<Long, byte[]> entry : storedPages.entrySet()) {
            Page page = Page.fromBytes(entry.getKey(), entry.getValue());
            if (page.pageSize() != pageSize) {
                throw new IllegalStateException(
                        "Page size mismatch for table " + name + ": " + page.pageSize()
                                + " instead of " + pageSize);
            }

            pages.put(page.id(), page);
            if (hasPrimaryKey) {
                indexPage(page);
            }
            rowCount += page.liveCount();
            if (page.id() > maxPageId) {
                maxPageId = page.id();
                lastPage = page;
            }
        }
        nextPageId = maxPageId + 1;
    }

    private void indexPage(Page page) {
        for (int slot = 0; slot < page.slotCount(); slot++) {
            byte[] row = page.read(slot);
            if (row == null) {
                continue;
            }

            Key key = codec.keyOf(codec.decodeValues(row, 0, row.length));
            RowId rowId = new RowId(page.id(), slot);
            if (primaryIndex.containsKey(key)) {
                throw new IllegalStateException(
                        "Duplicate primary key in table " + name + ": " + key);
            }
            primaryIndex.put(key, rowId);
        }
    }

    private void ensureActive() {
        if (dropped) {
            throw new IllegalStateException("Table has been dropped: " + name);
        }
    }

    private void persist(Page page) {
        if (pageStore != null) {
            pageStore.save(page.id(), page.toBytes());
        }
    }

    private Page requirePage(RowId rowId) {
        Page page = pages.get(rowId.pageId());
        if (page == null) {
            throw new IllegalArgumentException("Page does not exist: " + rowId.pageId());
        }
        return page;
    }
}
