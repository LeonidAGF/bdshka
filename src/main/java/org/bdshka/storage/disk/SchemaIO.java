package org.bdshka.storage.disk;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.bdshka.storage.Schema;
import org.bdshka.storage.SchemaImpl;
import org.bdshka.storage.table.Column;
import org.bdshka.storage.table.ColumnType;
import org.bdshka.storage.table.ColumnValueConverter;

final class SchemaIO {

    static final String FILE_NAME = "schema.meta";

    private static final int MAGIC = 0x42445348;
    private static final int VERSION = 1;

    record LoadedSchema(String tableName, Schema schema, int pageSize) {
    }

    private SchemaIO() {
    }

    static void write(Path file, String tableName, Schema schema, int pageSize) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(tableName, "tableName");
        Objects.requireNonNull(schema, "schema");

        Path parent = file.toAbsolutePath().getParent();
        Path temporary = null;
        try {
            Files.createDirectories(parent);
            temporary = Files.createTempFile(parent, file.getFileName().toString(), ".tmp");
            try (DataOutputStream output =
                         new DataOutputStream(Files.newOutputStream(temporary))) {
                output.writeInt(MAGIC);
                output.writeInt(VERSION);
                output.writeUTF(tableName);
                output.writeInt(pageSize);

                List<Column> columns = schema.getColumns();
                output.writeInt(columns.size());
                for (Column column : columns) {
                    output.writeUTF(column.getName());
                    output.writeUTF(column.getType().name());
                    output.writeInt(column.getPosition());
                    output.writeBoolean(column.isNullable());
                    output.writeInt(column.getMaxLength());
                    output.writeBoolean(column.isPrimaryKey());
                    output.writeBoolean(column.isUnique());

                    Object defaultValue = column.getDefaultValue();
                    output.writeBoolean(defaultValue != null);
                    if (defaultValue != null) {
                        Object canonical =
                                ColumnValueConverter.convert(column, defaultValue);
                        writeValue(output, column.getType(), canonical);
                    }
                }
            }
            moveAtomically(temporary, file);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to write schema to " + file, exception);
        } finally {
            deleteTemporary(temporary);
        }
    }

    static LoadedSchema read(Path file) {
        Objects.requireNonNull(file, "file");
        try (DataInputStream input = new DataInputStream(
                new BufferedInputStream(Files.newInputStream(file)))) {
            if (input.readInt() != MAGIC) {
                throw new IllegalStateException("Invalid schema file: " + file);
            }
            int version = input.readInt();
            if (version != VERSION) {
                throw new IllegalStateException("Unsupported schema version: " + version);
            }

            String tableName = input.readUTF();
            int pageSize = input.readInt();
            int columnCount = input.readInt();
            if (columnCount <= 0) {
                throw new IllegalStateException("Schema must contain at least one column");
            }

            List<Column> columns = new ArrayList<>(columnCount);
            for (int i = 0; i < columnCount; i++) {
                String name = input.readUTF();
                ColumnType type = ColumnType.valueOf(input.readUTF());
                int position = input.readInt();
                boolean nullable = input.readBoolean();
                int maxLength = input.readInt();
                boolean primaryKey = input.readBoolean();
                boolean unique = input.readBoolean();
                Object defaultValue = input.readBoolean()
                        ? readValue(input, type)
                        : null;
                columns.add(new Column(name, type, position, nullable,
                        defaultValue, maxLength, primaryKey, unique));
            }
            return new LoadedSchema(tableName, new SchemaImpl(columns), pageSize);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to read schema from " + file, exception);
        }
    }

    private static void writeValue(DataOutputStream output, ColumnType type, Object value)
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

    private static Object readValue(DataInputStream input, ColumnType type) throws IOException {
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

    private static void writeString(DataOutputStream output, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readString(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0) {
            throw new IOException("Invalid string length: " + length);
        }
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target,
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteTemporary(Path temporary) {
        if (temporary == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException ignored) {
        }
    }
}
