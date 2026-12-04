package com.bgcontrol.plus.shizuku;

import android.os.ParcelFileDescriptor;

interface IUserService {
    void destroy() = 16777114;
    String execute(String command) = 1;
    /** Abre um arquivo só para leitura, com o acesso do shell (Android/data, obb). */
    ParcelFileDescriptor openFile(String path) = 2;
}
