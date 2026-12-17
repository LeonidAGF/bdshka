package org.bdshka;

public class Constants {
    public static final int PORT =  4455; //Integer.parseInt(System.getProperty("PORT"));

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
