package de.firetvstick2k2.nebulastream;

import android.os.ParcelFileDescriptor;

interface IUserService {
    void destroy() = 57320;
    void exit() = 1;
    String listFilesJson(String path);
    boolean createDirectory(String path);
    boolean rename(String path, String newName);
    boolean delete(String path);
    boolean copy(String source, String target);
    boolean move(String source, String target);
    ParcelFileDescriptor openFile(String path, int mode);
}