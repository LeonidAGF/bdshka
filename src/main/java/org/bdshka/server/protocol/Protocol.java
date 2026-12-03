package org.bdshka.server.protocol;

public final class Protocol {

    private Protocol() {
    }
    public static final int PROTOCOL_VERSION = 196608; //PostgreSQL protocol 3.0
    //frontend to backend
    public static final byte MSG_QUERY = 'Q';//sql запрос от коиента
    public static final byte MSG_TERMINATE = 'X';//завершающее сообщение
    //backend to frontend
    public static final byte MSG_AUTH = 'R';//ауф
    public static final byte MSG_READY_FOR_QUERY = 'Z';//готов принимать запросы, когда закончил обработку запроса и готов к следующему
    public static final byte MSG_ROW_DESCRIPTION = 'T';//описание колонок результата
    public static final byte MSG_DATA_ROW = 'D';//данные одной колонки
    public static final byte MSG_COMMAND_COMPLETE = 'C';//sql команда выполнена
    public static final byte MSG_EMPTY_QUERY = 'I';//пустой sql запрос
    public static final byte MSG_ERROR = 'E';//ерор
    //auth
    public static final int AUTH_OK = 0;
    //transaction status
    public static final byte TX_IDLE = 'I';//клиент не в транзакции

    public static final String PROTOCOL_VIOLATION = "08P01";//код ошибки нарушения протокола
}