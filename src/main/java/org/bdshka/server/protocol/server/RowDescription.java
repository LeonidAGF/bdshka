package org.bdshka.server.protocol.server;

import java.util.List;

import org.bdshka.Constants;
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
            body.cstring(column.name()).int32(0).int16(0).int32(column.pgOid()).int16(Constants.typeLength(column.pgOid())).int32(-1).int16(TEXT_FORMAT);
            //сначала название колонки, потом table OID которого нет, номер столбца, oid типа данных,указание на текстовый формат
        }
    }

}