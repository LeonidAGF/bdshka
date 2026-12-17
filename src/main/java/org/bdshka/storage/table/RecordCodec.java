package org.bdshka.storage.table;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.bdshka.storage.Record;
import org.bdshka.storage.RecordImpl;
import org.bdshka.storage.Schema;
import org.bdshka.storage.SchemaImpl;

// Проверяет, сериализует и десериализует строки одной таблицы.
final class RecordCodec {

    private static final int NULL_FLAG = 0;
    private static final int VALUE_FLAG = 1;

    private final Schema schema;
    private final List<Column> columns;
    private final List<Integer> primaryKeyIndexes;

    RecordCodec(Schema schema) {
        this.schema = Objects.requireNonNull(schema, "schema");
        this.columns = schema.getColumns();
        this.primaryKeyIndexes = findPrimaryKeyIndexes(schema);
    }

    Object[] normalize(Record record) {
        Objects.requireNonNull(record, "record");
        Object[] values = new Object[columns.size()];
        for (int i = 0; i < columns.size(); i++) {
            values[i] = normalizeValue(columns.get(i), record.get(i));
        }
        return values;
    }

    Key keyOf(Object[] values) {
        if (primaryKeyIndexes.isEmpty()) {
            throw new IllegalStateException("Table has no primary key");
        }
        Object[] keyValues = new Object[primaryKeyIndexes.size()];
        for (int i = 0; i < primaryKeyIndexes.size(); i++) {
            keyValues[i] = values[primaryKeyIndexes.get(i)];
        }
        return Key.of(keyValues);
    }

    byte[] encode(Object[] values) {
        Objects.requireNonNull(values, "values");
        if (values.length != columns.size()) {
            throw new IllegalArgumentException("Value count does not match schema");
        }

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                for (int i = 0; i < columns.size(); i++) {
                    Object value = values[i];
                    if (value == null) {
                        output.writeByte(NULL_FLAG);
                    } else {
                        output.writeByte(VALUE_FLAG);
                        ColumnValueIO.writeValue(output, columns.get(i).getType(), value);
                    }
                }
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    Record decode(byte[] data, int offset, int length) {
        return new RecordImpl(schema, decodeValues(data, offset, length));
    }

    Object[] decodeValues(byte[] data, int offset, int length) {
        try (DataInputStream input =
                     new DataInputStream(new ByteArrayInputStream(data, offset, length))) {
            Object[] values = new Object[columns.size()];
            for (int i = 0; i < columns.size(); i++) {
                int flag = input.readUnsignedByte();
                values[i] = flag == NULL_FLAG
                        ? null
                        : ColumnValueIO.readValue(input, columns.get(i).getType());
            }
            return values;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Corrupted row data", exception);
        }
    }

    private static List<Integer> findPrimaryKeyIndexes(Schema schema) {
        if (schema instanceof SchemaImpl schemaImpl) {
            return schemaImpl.getPrimaryKeyIndexes();
        }

        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < schema.getColumns().size(); i++) {
            if (schema.getColumns().get(i).isPrimaryKey()) {
                indexes.add(i);
            }
        }
        return List.copyOf(indexes);
    }

    private Object normalizeValue(Column column, Object value) {
        if (value == null) {
            if (!column.isNullable() || column.isPrimaryKey()) {
                Object defaultValue = column.getDefaultValue();
                if (defaultValue == null) {
                    throw new IllegalArgumentException(
                            "Column " + column.getName() + " must not be null");
                }
                value = defaultValue;
            } else {
                return null;
            }
        }

        Object converted = ColumnValueConverter.convert(column, value);
        if (converted instanceof String text && column.getMaxLength() > 0 && text.length() > column.getMaxLength()) {
            throw new IllegalArgumentException(
                    "Value for column " + column.getName() + " exceeds max length "
                            + column.getMaxLength());
        }
        return converted;
    }

}
