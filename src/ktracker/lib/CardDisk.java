package ktracker.lib;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.Vector;

import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;
import javax.microedition.io.file.FileSystemRegistry;

// the only class that uses JSR-75, phones without it never load it
final class CardDisk extends Disk {
    private static FileConnection conn(String path, int mode) throws IOException {
        try {
            return (FileConnection) Connector.open(path, mode);
        } catch (IllegalArgumentException e) {
            return (FileConnection) Connector.open(Files.escape(path), mode);
        }
    }

    Vector roots() {
        Vector v = new Vector();
        Enumeration e = FileSystemRegistry.listRoots();
        while (e.hasMoreElements()) v.addElement("file:///" + e.nextElement());
        return v;
    }

    Vector names(String dir) throws IOException {
        FileConnection c = conn(dir, Connector.READ);
        Vector v = new Vector();
        try {
            for (Enumeration e = c.list(); e.hasMoreElements();) v.addElement(e.nextElement());
        } finally {
            c.close();
        }
        return v;
    }

    boolean exists(String path) throws IOException {
        FileConnection c = conn(path, Connector.READ);
        try {
            return c.exists();
        } finally {
            c.close();
        }
    }

    long size(String path) throws IOException {
        FileConnection c = conn(path, Connector.READ);
        try {
            return c.fileSize();
        } finally {
            c.close();
        }
    }

    void delete(String path) throws IOException {
        FileConnection c = conn(path, Connector.READ_WRITE);
        try {
            if (c.exists()) c.delete();
        } finally {
            c.close();
        }
    }

    void rename(String path, String name) throws IOException {
        FileConnection c = conn(path, Connector.READ_WRITE);
        try {
            c.rename(name);
        } finally {
            c.close();
        }
    }

    void mkdir(String path) throws IOException {
        FileConnection c = conn(path, Connector.READ_WRITE);
        try {
            if (!c.exists()) c.mkdir();
        } finally {
            c.close();
        }
    }

    InputStream in(String path) throws IOException { return new In(conn(path, Connector.READ)); }

    OutputStream out(String path) throws IOException {
        FileConnection c = conn(path, Connector.READ_WRITE);
        if (c.exists()) c.delete();
        c.create();
        return new Out(c);
    }

    private static final class In extends InputStream {
        private final FileConnection c;
        private final InputStream s;

        In(FileConnection c) throws IOException {
            this.c = c;
            s = c.openInputStream();
        }

        public int read() throws IOException { return s.read(); }

        public int read(byte[] b, int o, int n) throws IOException { return s.read(b, o, n); }

        public long skip(long n) throws IOException { return s.skip(n); }

        public void close() throws IOException {
            try {
                s.close();
            } finally {
                c.close();
            }
        }
    }

    private static final class Out extends OutputStream {
        private final FileConnection c;
        private final OutputStream s;

        Out(FileConnection c) throws IOException {
            this.c = c;
            s = c.openOutputStream();
        }

        public void write(int b) throws IOException { s.write(b); }

        public void write(byte[] b, int o, int n) throws IOException { s.write(b, o, n); }

        public void flush() throws IOException { s.flush(); }

        public void close() throws IOException {
            try {
                s.close();
            } finally {
                c.close();
            }
        }
    }
}
