package org.bdshka.server.protocol.server;

import java.util.List;

import org.bdshka.engine.QueryResult;
import org.bdshka.server.protocol.MessageWriter;
import org.bdshka.server.protocol.Protocol;
import org.bdshka.server.protocol.ServerMessage;

public final class RowDescription implements ServerMessage {

    private static final int TEXT_FORMAT = 0;//отправка в текстовом а не бинарном ормает

    private final List<QueryResult.ResultColumn> columns;

    public RowDescription(List<QueryResult.ResultColumn> columns) {
        this.columns = List.copyOf(columns);
    }

    @Override
    public char type() {
        return Protocol.MSG_ROW_DESCRIPTION;
    }

    @Override
    public void write(MessageWriter.Body body) {
        body.int16(columns.size());
        for (QueryResult.ResultColumn column : columns) {
            body.cstring(column.name()).int32(0).int16(0).int32(column.pgOid()).int16(typeLength(column.pgOid())).int32(-1).int16(TEXT_FORMAT);
            //сначала название колонки, потом table OID которого нет, номер столбца, oid типа данных,указание на текстовый формат
        }
    }

    public static int typeLength(int pgOid) {
        //OID типов данных
        return switch (pgOid) {
            case 16 -> 1;//bool
            case 21 -> 2;//smallint
            case 23, 700, 1082 -> 4;//int,real,date
            case 20, 701, 1083, 1114 -> 8;//bigint,double,time,timestamp
            default -> -1;//переменная длина, например для строк
        };
    }
}