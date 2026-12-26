package ktracker.lib;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.Enumeration;
import java.util.Hashtable;

import javax.microedition.rms.RecordStore;

public final class Store {
    private static Hashtable t;

    private Store() {}

    private static void load() {
        if (t != null) return;
        t = new Hashtable();
        try {
            RecordStore rs = RecordStore.openRecordStore("settings", true);
            if (rs.getNumRecords() > 0) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(rs.getRecord(1)));
                for (int n = in.readShort(); n > 0; n--) {
                    String k = in.readUTF();
                    t.put(k, in.readUTF());
                }
            }
            rs.closeRecordStore();
        } catch (Exception e) {}
    }

    public static String get(String k, String def) {
        load();
        String s = (String) t.get(k);
        return s == null ? def : s;
    }

    public static int get(String k, int def) {
        String s = get(k, null);
        return s == null ? def : Str.num(s, def);
    }

    public static void put(String k, int v) { put(k, String.valueOf(v)); }

    public static void put(String k, String v) {
        load();
        if (v == null) t.remove(k);
        else if (v.equals(t.get(k))) return;
        else t.put(k, v);
        save();
    }

    private static void save() {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            DataOutputStream o = new DataOutputStream(bo);
            o.writeShort(t.size());
            Enumeration e = t.keys();
            while (e.hasMoreElements()) {
                String x = (String) e.nextElement();
                o.writeUTF(x);
                o.writeUTF((String) t.get(x));
            }
            byte[] b = bo.toByteArray();
            RecordStore rs = RecordStore.openRecordStore("settings", true);
            if (rs.getNumRecords() == 0) rs.addRecord(b, 0, b.length);
            else rs.setRecord(1, b, 0, b.length);
            rs.closeRecordStore();
        } catch (Exception ex) {}
    }
}
