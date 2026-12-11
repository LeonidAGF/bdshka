package org.bdshka;

import org.bdshka.engine.SqlEngine;
import org.bdshka.engine.SqlEngineImpl;
import org.bdshka.server.Server;
import org.bdshka.sql.SqlParser;
import org.bdshka.sql.SqlParserImpl;
import org.bdshka.sql.StatementExecutor;
import org.bdshka.sql.TypeMapper;
import org.bdshka.sql.TypeMapperImpl;
import org.bdshka.sql.executors.CreateTableExecutor;
import org.bdshka.sql.executors.DeleteExecutor;
import org.bdshka.sql.executors.DropTableExecutor;
import org.bdshka.sql.executors.InsertExecutor;
import org.bdshka.sql.executors.SelectExecutor;
import org.bdshka.sql.executors.UpdateExecutor;
import org.bdshka.storage.MemoryStorage;
import org.bdshka.storage.Storage;
import org.bdshka.storage.disk.DiskStorage;

import java.nio.file.Path;
import java.util.List;

import static org.bdshka.Constants.PORT;

public class Main {

    public static void main(String[] args) throws Exception {

        String dataDirectory = System.getProperty(
                "bdshka.data.dir", System.getenv("BDSHKA_DATA_DIR"));
        Storage storage = dataDirectory == null || dataDirectory.isBlank()
                ? new MemoryStorage()
                : new DiskStorage(Path.of(dataDirectory));
        SqlParser parser = new SqlParserImpl();
        TypeMapper typeMapper = new TypeMapperImpl();
        List<StatementExecutor> executors = List.of(
                new CreateTableExecutor(storage, typeMapper),
                new InsertExecutor(storage),
                new UpdateExecutor(storage),
                new DeleteExecutor(storage),
                new SelectExecutor(storage),
                new DropTableExecutor(storage)
        );
        SqlEngine engine = new SqlEngineImpl(
                parser,
                executors
        );
        Server server = new Server(
                PORT,
                engine
        );
        server.start();
    }
}