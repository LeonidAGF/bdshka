Message {
private final byte type;
private final byte[] payload;
}

Startup msg{
len: 4 байта вформате BIG_ENDIAN
payload :params:
user-имя пользователя postgres
database-база, к которой подключаемся testdb
client_encoding-кодировка клиента UTF8
application_name-имя приложения psql, pgjdbc
options-runtime-параметры search_path=myschema
replication-режим репликации
}

Normal msg{

    type: 1байт

len: 4 байта вформате BIG_ENDIAN
payload

}

    public static final int PROTOCOL_VERSION = 196608; //PostgreSQL protocol 3.0
    //frontend to backend
    MSG_QUERY = 'Q';//sql запрос от коиента
    MSG_TERMINATE = 'X';//завершающее сообщение
    //backend to frontend
    MSG_AUTH = 'R';//ауф
    MSG_READY_FOR_QUERY = 'Z';//готов принимать запросы, когда закончил обработку запроса и готов к следующему
    MSG_ROW_DESCRIPTION = 'T';//описание колонок результата
    MSG_DATA_ROW = 'D';//данные одной колонки
    MSG_COMMAND_COMPLETE = 'C';//sql команда выполнена
    MSG_EMPTY_QUERY = 'I';//пустой sql запрос
    MSG_ERROR = 'E';//ерор
    //auth
    AUTH_OK = 0;
    //transaction status
    TX_IDLE = 'I';//клиент не в транзакции
    PROTOCOL_VIOLATION = "08P01";//код ошибки нарушения протокола

https://www.postgresql.org/docs/17/protocol-message-formats.html
https://www.postgresql.org/docs/current/protocol-flow.html
https://www.postgresql.org/docs/current/errcodes-appendix.html
