package ktracker.lib;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;

abstract class Disk {
    abstract Vector roots();

    abstract Vector names(String dir) throws IOException;

    abstract boolean exists(String path) throws IOException;

    abstract long size(String path) throws IOException;

    abstract void delete(String path) throws IOException;

    abstract void rename(String path, String name) throws IOException;

    abstract void mkdir(String path) throws IOException;

    abstract InputStream in(String path) throws IOException;

    abstract OutputStream out(String path) throws IOException;
}
