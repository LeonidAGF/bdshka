package org.bdshka.storage.table;

import java.util.Map;

// Хранилище сериализованных страниц.
public interface PageStore {

    Map<Long, byte[]> loadAll();

    void save(long pageId, byte[] data);

    void deleteAll();
}
