package com.michrohm.qqref;

import android.util.Log;
import java.io.PrintWriter;
import java.io.StringWriter;

public class CrashHandler implements Thread.UncaughtExceptionHandler {

    private final StringBuilder errorMessage = new StringBuilder();
    private final StringBuilder softwareInfo = new StringBuilder();
    private final StringBuilder dateInfo = new StringBuilder();

    @Override
    public void uncaughtException(Thread thread, Throwable exception) {
        StringWriter stackTrace = new StringWriter();
        exception.printStackTrace(new PrintWriter(stackTrace));

        errorMessage.append(stackTrace.toString());

        Log.d("Error", errorMessage.toString());
        Log.d("Software", softwareInfo.toString());
        Log.d("Date", dateInfo.toString());

        android.os.Process.killProcess(android.os.Process.myPid());
        System.exit(2);
    }
}
