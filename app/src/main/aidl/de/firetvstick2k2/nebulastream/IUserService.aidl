package de.firetvstick2k2.nebulastream;

import android.os.ParcelFileDescriptor;

interface IUserService {
    void destroy() = 57320;
    void exit() = 1;
    ParcelFileDescriptor getFD(String path, int mode) = 3;

    String listFilesJson(String path) = 4;
    boolean createDirectory(String path) = 5;
    boolean rename(String path, String newName) = 6;
    boolean delete(String path) = 7;
    boolean copy(String source, String target) = 8;
    boolean move(String source, String target) = 9;
    ParcelFileDescriptor openFile(String path, int mode) = 10;
}
    String listAccessibleRootsJson() = 11;
}
