Message {
private final byte type;
private final byte[] payload;
}

Startup msg{
len: 4 байта вформате BIG_ENDIAN
payload
}

Normal msg{

    type: 1байт
len: 4 байта вформате BIG_ENDIAN
payload

}