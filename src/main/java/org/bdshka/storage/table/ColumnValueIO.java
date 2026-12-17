package org.bdshka.storage.table;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class ColumnValueIO {

    private ColumnValueIO() {
    }

    public static void writeValue(DataOutputStream output, ColumnType type, Object value)
            throws IOException {
        switch (type) {
            case SMALLINT -> output.writeShort((Short) value);
            case INT -> output.writeInt((Integer) value);
            case BIGINT -> output.writeLong((Long) value);
            case DOUBLE -> output.writeDouble((Double) value);
            case REAL -> output.writeFloat((Float) value);
            case DECIMAL -> writeString(output, value.toString());
            case BOOLEAN -> output.writeBoolean((Boolean) value);
            case VARCHAR, CHAR, TEXT -> writeString(output, (String) value);
            case DATE -> output.writeLong(((LocalDate) value).toEpochDay());
            case TIME -> output.writeLong(((LocalTime) value).toNanoOfDay());
            case TIMESTAMP -> {
                LocalDateTime timestamp = (LocalDateTime) value;
                output.writeLong(timestamp.toLocalDate().toEpochDay());
                output.writeLong(timestamp.toLocalTime().toNanoOfDay());
            }
            case BYTEA -> {
                byte[] bytes = (byte[]) value;
                output.writeInt(bytes.length);
                output.write(bytes);
            }
        }
    }

    public static Object readValue(DataInputStream input, ColumnType type) throws IOException {
        return switch (type) {
            case SMALLINT -> input.readShort();
            case INT -> input.readInt();
            case BIGINT -> input.readLong();
            case DOUBLE -> input.readDouble();
            case REAL -> input.readFloat();
            case DECIMAL -> new BigDecimal(readString(input));
            case BOOLEAN -> input.readBoolean();
            case VARCHAR, CHAR, TEXT -> readString(input);
            case DATE -> LocalDate.ofEpochDay(input.readLong());
            case TIME -> LocalTime.ofNanoOfDay(input.readLong());
            case TIMESTAMP -> LocalDateTime.of(
                    LocalDate.ofEpochDay(input.readLong()),
                    LocalTime.ofNanoOfDay(input.readLong()));
            case BYTEA -> {
                int length = input.readInt();
                if (length < 0) {
                    throw new IOException("Invalid byte array length: " + length);
                }
                byte[] bytes = new byte[length];
                input.readFully(bytes);
                yield bytes;
            }
        };
    }

    public static void writeString(DataOutputStream output, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    public static String readString(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0) {
            throw new IOException("Invalid string length: " + length);
        }
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
