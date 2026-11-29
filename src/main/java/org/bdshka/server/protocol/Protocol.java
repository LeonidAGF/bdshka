package org.bdshka.server.protocol;

public final class Protocol {
    private Protocol() {}

    // Версия протокола
    public static final int PROTOCOL_VERSION = 196608;

    // Frontend → Backend
    public static final byte MSG_QUERY       = 'Q';
    public static final byte MSG_TERMINATE   = 'X';
    public static final byte MSG_PASSWORD    = 'p';

    // Backend → Frontend
    public static final byte MSG_AUTH              = 'R';
    public static final byte MSG_PARAMETER_STATUS  = 'S';
    public static final byte MSG_BACKEND_KEY_DATA  = 'K';
    public static final byte MSG_READY_FOR_QUERY   = 'Z';
    public static final byte MSG_ROW_DESCRIPTION   = 'T';
    public static final byte MSG_DATA_ROW          = 'D';
    public static final byte MSG_COMMAND_COMPLETE  = 'C';
    public static final byte MSG_EMPTY_QUERY       = 'I';
    public static final byte MSG_ERROR             = 'E';

    // Коды AuthenticationRequest
    public static final int AUTH_OK                 = 0;
    public static final int AUTH_CLEARTEXT_PASSWORD = 3;
    public static final int AUTH_MD5_PASSWORD       = 5;

    // Статус транзакции в ReadyForQuery
    public static final byte TX_IDLE            = 'I';
    public static final byte TX_IN_TRANSACTION  = 'T';
    public static final byte TX_FAILED          = 'E';


    public static final String PROTOCOL_VIOLATION = "08P01";
    public static final String INVALID_PASSWORD = "28P01";
}