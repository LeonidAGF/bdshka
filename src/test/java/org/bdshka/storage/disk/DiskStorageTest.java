package org.bdshka.storage.disk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bdshka.storage.Cursor;
import org.bdshka.storage.Record;
import org.bdshka.storage.RecordImpl;
import org.bdshka.storage.RowCursor;
import org.bdshka.storage.Schema;
import org.bdshka.storage.SchemaImpl;
import org.bdshka.storage.table.Column;
import org.bdshka.storage.table.ColumnType;
import org.bdshka.storage.table.Key;
import org.bdshka.storage.table.RowId;
import org.bdshka.storage.table.Table;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiskStorageTest {

    private static Schema schema() {
        return new SchemaImpl(List.of(
                new Column("id", ColumnType.INT, 0, false, null, 0, true, true),
                new Column("name", ColumnType.VARCHAR, 1, true, null, 32, false, false),
                new Column("active", ColumnType.BOOLEAN, 2, false, true, 0, false, false)
        ));
    }

    private static Record row(Schema schema, int id, String name) {
        return new RecordImpl(schema, id, name, true);
    }

    @Test
    void persistsRowsAndSchema(@TempDir Path directory) {
        Schema schema = schema();
        DiskStorage storage = new DiskStorage(directory);
        Table table = storage.createTable("users", schema);
        RowId alice = table.insert(row(schema, 1, "Alice"));
        RowId bob = table.insert(row(schema, 2, "Bob"));

        table.update(bob, row(schema, 2, "Bob Updated"));
        table.delete(alice);

        DiskStorage reopened = new DiskStorage(directory);
        assertTrue(reopened.tableNames().contains("users"));
        Table users = reopened.getTable("users");

        assertEquals("users", users.name());
        assertEquals(3, users.getSchema().getColumns().size());
        assertEquals(true, users.getSchema().getColumn("active").getDefaultValue());
        try (Cursor missing = users.lookup(Key.of(1))) {
            assertFalse(missing.hasNext());
        }
        try (Cursor cursor = users.lookup(Key.of(2))) {
            assertTrue(cursor.hasNext());
            assertEquals("Bob Updated", cursor.next().get("name"));
        }

        users.insert(row(users.getSchema(), 3, "Carol"));
        DiskStorage reopenedAgain = new DiskStorage(directory);
        try (Cursor cursor = reopenedAgain.getTable("users").lookup(Key.of(3))) {
            assertTrue(cursor.hasNext());
            assertEquals("Carol", cursor.next().get("name"));
        }
    }

    @Test
    void persistsMultiplePages(@TempDir Path directory) {
        Schema schema = schema();
        DiskStorage storage = new DiskStorage(directory, 1024);
        Table table = storage.createTable("items", schema);
        for (int id = 1; id <= 100; id++) {
            table.insert(row(schema, id, "item-" + id));
        }

        DiskStorage reopened = new DiskStorage(directory);
        Table items = reopened.getTable("items");

        Set<Integer> ids = new HashSet<>();
        try (RowCursor cursor = items.scan()) {
            while (cursor.hasNext()) {
                RowCursor.Entry entry = cursor.next();
                assertTrue(ids.add((Integer) entry.record().get("id")));
            }
        }
        assertEquals(100, ids.size());
    }

    @Test
    void dropTableRemovesFiles(@TempDir Path directory) {
        DiskStorage storage = new DiskStorage(directory);
        storage.createTable("users", schema());

        storage.dropTable("users", false);

        DiskStorage reopened = new DiskStorage(directory);
        assertFalse(reopened.tableNames().contains("users"));
        assertFalse(reopened.findTable("users").isPresent());
    }

    @Test
    void rejectsDuplicateAndMissingTable(@TempDir Path directory) {
        DiskStorage storage = new DiskStorage(directory);
        storage.createTable("users", schema());

        assertThrows(IllegalArgumentException.class,
                () -> storage.createTable("users", schema()));
        assertThrows(IllegalArgumentException.class, () -> storage.dropTable("missing", false));
        storage.dropTable("missing", true);
    }
}
