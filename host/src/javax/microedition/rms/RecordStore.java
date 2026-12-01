package javax.microedition.rms;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** RecordStore 垫层：以文件持久化在应用私有目录。 */
public class RecordStore {
    static final File DIR = new File(com.yg.dnfgunner.MainActivity.instance.getFilesDir(), "rms");

    final String name;
    final List<byte[]> records = new ArrayList<byte[]>();
    boolean open = true;

    RecordStore(String name) {
        this.name = name;
        load();
    }

    File file() {
        DIR.mkdirs();
        return new File(DIR, "store_" + name + ".dat");
    }

    void load() {
        try {
            File f = file();
            if (!f.exists()) return;
            byte[] all = new byte[(int) f.length()];
            java.io.FileInputStream in = new FileInputStream(f);
            int n = in.read(all);
            in.close();
            DataInputStream din = new DataInputStream(new ByteArrayInputStream(all, 0, Math.max(0, n)));
            int cnt = din.readInt();
            for (int i = 0; i < cnt; i++) {
                int len = din.readInt();
                byte[] r = new byte[len];
                din.readFully(r);
                records.add(r);
            }
        } catch (Throwable ignored) {
        }
    }

    synchronized void save() {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream dou = new DataOutputStream(bos);
            dou.writeInt(records.size());
            for (byte[] r : records) {
                dou.writeInt(r.length);
                dou.write(r);
            }
            FileOutputStream out = new FileOutputStream(file());
            out.write(bos.toByteArray());
            out.close();
        } catch (Throwable ignored) {
        }
    }

    public static String[] listRecordStores() {
        File[] fs = DIR.listFiles();
        if (fs == null) return null;
        List<String> out = new ArrayList<String>();
        for (File f : fs) {
            if (f.getName().startsWith("store_") && f.getName().endsWith(".dat")) {
                out.add(f.getName().substring(6, f.getName().length() - 4));
            }
        }
        return out.toArray(new String[0]);
    }

    public static void deleteRecordStore(String name) throws RecordStoreException {
        new File(DIR, "store_" + name + ".dat").delete();
    }

    public static RecordStore openRecordStore(String name, boolean createIfNecessary) throws RecordStoreException {
        return new RecordStore(name);
    }

    public static RecordStore openRecordStore(String name, boolean createIfNecessary, int authmode, boolean volatileFlag) throws RecordStoreException {
        return new RecordStore(name);
    }

    public void closeRecordStore() throws RecordStoreException {
        open = false;
    }

    public String getName() {
        return name;
    }

    public int getNumRecords() throws RecordStoreException {
        return records.size();
    }

    public int getSize() {
        int s = 0;
        for (byte[] r : records) s += r.length + 8;
        return s;
    }

    public int getSizeAvailable() {
        return 1 << 20;
    }

    public int getVersion() {
        return 1;
    }

    public int getNextRecordID() {
        return records.size() + 1;
    }

    public int getRecordSize(int id) throws InvalidRecordIDException, RecordStoreException {
        return getRecord(id).length;
    }

    public int getRecord(int id, byte[] buffer, int offset) throws RecordStoreException {
        byte[] r = getRecord(id);
        System.arraycopy(r, 0, buffer, offset, r.length);
        return r.length;
    }

    public byte[] getRecord(int id) throws RecordStoreException {
        if (id < 1 || id > records.size()) throw new InvalidRecordIDException();
        return records.get(id - 1);
    }

    public void setRecord(int id, byte[] newData, int offset, int numBytes) throws RecordStoreException {
        if (id < 1 || id > records.size()) throw new InvalidRecordIDException();
        byte[] r = new byte[numBytes];
        System.arraycopy(newData, offset, r, 0, numBytes);
        records.set(id - 1, r);
        save();
    }

    public int addRecord(byte[] data, int offset, int numBytes) throws RecordStoreException {
        byte[] r = new byte[numBytes];
        if (data != null && numBytes > 0) System.arraycopy(data, offset, r, 0, numBytes);
        records.add(r);
        save();
        return records.size();
    }

    public void deleteRecord(int id) throws RecordStoreException {
        if (id < 1 || id > records.size()) throw new InvalidRecordIDException();
        records.remove(id - 1);
        save();
    }
}
