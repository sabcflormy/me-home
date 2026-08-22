package com.example.imnearhome;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Логирование событий в текстовый файл.
 *
 * Два места записи:
 * 1) getExternalFilesDir() — приватная папка приложения. Работает без
 *    разрешений на любой версии Android, используется для просмотра лога
 *    прямо в приложении.
 * 2) Documents/MeHome.txt — публичная папка. На Android 10+ публичные папки
 *    защищены Scoped Storage, поэтому пишем через MediaStore (официальный
 *    способ создавать свои файлы в Documents без разрешения на всё
 *    хранилище). На Android 9 и старее — обычная запись в файл.
 *
 * android.jar, с которым мы собираем (API 23), не знает столбцы MediaStore
 * уровня API 29 (relative_path и т.п.) — используем их как обычные строки
 * в ContentValues/проекции, без обращения к символьным константам, поэтому
 * компилируется нормально и без рефлексии.
 */
public class Logger {

    private static final String LOG_FILE_NAME = "imnearhome_log.txt";
    private static final String PUBLIC_FILE_NAME = "MeHome.txt";
    private static final int MAX_LINES_SHOWN = 300;

    public static synchronized void log(Context context, String message) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String line = "[" + timestamp + "] " + message;

        writePrivateCopy(context, LOG_FILE_NAME, line);
        writePublicDocuments(context, PUBLIC_FILE_NAME, line);
    }

    private static final String ALL_CONNECTIONS_FILE_NAME = "all_connections.txt";

    /**
     * Отдельный, более простой лог для правила "Все другие" — по одной строке
     * "дата | SSID" на каждое подключение, в отдельном файле, не
     * перемешиваясь с подробным техническим логом службы.
     */
    public static synchronized void logConnection(Context context, String ssid) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String line = timestamp + " | SSID: " + ssid;
        writePrivateCopy(context, ALL_CONNECTIONS_FILE_NAME, line);
        writePublicDocuments(context, ALL_CONNECTIONS_FILE_NAME, line);
    }

    public static String getAllConnectionsLogPath(Context context) {
        File dir = context.getApplicationContext().getExternalFilesDir(null);
        String privatePath = dir == null ? "недоступно" : new File(dir, ALL_CONNECTIONS_FILE_NAME).getAbsolutePath();
        return privatePath + "\nDocuments/" + ALL_CONNECTIONS_FILE_NAME;
    }

    private static void writePrivateCopy(Context context, String fileName, String line) {
        try {
            File dir = context.getApplicationContext().getExternalFilesDir(null);
            if (dir != null) {
                if (!dir.exists()) dir.mkdirs();
                FileWriter writer = new FileWriter(new File(dir, fileName), true);
                writer.write(line + "\n");
                writer.close();
            }
        } catch (IOException ignored) {
        }
    }

    private static void writePublicDocuments(Context context, String fileName, String line) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                writeViaMediaStore(context, fileName, line);
            } else {
                writeLegacyDirectFile(fileName, line);
            }
        } catch (Exception ignored) {
        }
    }

    private static void writeViaMediaStore(Context context, String fileName, String line) throws Exception {
        ContentResolver resolver = context.getApplicationContext().getContentResolver();
        Uri collection = Uri.parse("content://media/external/file");

        Uri fileUri = findExistingDocument(resolver, collection, fileName);

        if (fileUri == null) {
            ContentValues values = new ContentValues();
            values.put("_display_name", fileName);
            values.put("mime_type", "text/plain");
            values.put("relative_path", "Documents/");
            fileUri = resolver.insert(collection, values);
        }

        if (fileUri != null) {
            OutputStream out = resolver.openOutputStream(fileUri, "wa");
            if (out != null) {
                out.write((line + "\n").getBytes("UTF-8"));
                out.close();
            }
        }
    }

    private static Uri findExistingDocument(ContentResolver resolver, Uri collection, String fileName) {
        Cursor cursor = null;
        try {
            cursor = resolver.query(collection,
                    new String[]{"_id"},
                    "_display_name=? AND relative_path=?",
                    new String[]{fileName, "Documents/"},
                    null);
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(0);
                return ContentUris.withAppendedId(collection, id);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    private static void writeLegacyDirectFile(String fileName, String line) throws IOException {
        File publicDocs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
        if (!publicDocs.exists()) publicDocs.mkdirs();
        FileWriter writer = new FileWriter(new File(publicDocs, fileName), true);
        writer.write(line + "\n");
        writer.close();
    }

    public static String readLog(Context context) {
        File dir = context.getApplicationContext().getExternalFilesDir(null);
        if (dir == null) return "(нет доступа к папке приложения)";
        File logFile = new File(dir, LOG_FILE_NAME);
        if (!logFile.exists()) return "(лог пока пуст — событий ещё не было)";
        try {
            BufferedReader reader = new BufferedReader(new FileReader(logFile));
            List<String> lines = new ArrayList<String>();
            String l;
            while ((l = reader.readLine()) != null) lines.add(l);
            reader.close();
            int start = Math.max(0, lines.size() - MAX_LINES_SHOWN);
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < lines.size(); i++) {
                sb.append(lines.get(i)).append("\n");
            }
            return sb.length() == 0 ? "(лог пока пуст)" : sb.toString();
        } catch (IOException e) {
            return "Ошибка чтения лога: " + e.getMessage();
        }
    }

    public static String getLogPath(Context context) {
        File dir = context.getApplicationContext().getExternalFilesDir(null);
        String privatePath = dir == null ? "недоступно" : new File(dir, LOG_FILE_NAME).getAbsolutePath();
        return privatePath + "\nDocuments/" + PUBLIC_FILE_NAME;
    }

    public static synchronized void clear(Context context) {
        try {
            File dir = context.getApplicationContext().getExternalFilesDir(null);
            if (dir != null) {
                File f = new File(dir, LOG_FILE_NAME);
                if (f.exists()) f.delete();
            }
        } catch (Exception ignored) {
        }
    }
    private static final String ALL_CONN_FILE_NAME = "all_connections.txt";

    /**
     * Логирует каждое Wi-Fi подключение: SSID + метка (правило или "—").
     * Вызывается из HomeAutomationService для любого SSID.
     * Пишет в приватную папку приложения + опционально по пути localPath.
     */
    public static synchronized void logAllConnection(Context context, String ssid,
                                                     String ruleLabel, String localPath) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String line = timestamp + " | SSID: " + ssid
                + " | правило: " + (ruleLabel != null ? ruleLabel : "—");

        // 1. Приватная папка приложения (всегда)
        writePrivateCopy(context, ALL_CONN_FILE_NAME, line);

        // 2. Публичная Documents/ (всегда, через MediaStore или legacy)
        writePublicDocuments(context, ALL_CONN_FILE_NAME, line);

        // 3. Кастомный путь (если задан и непустой)
        if (localPath != null && localPath.trim().length() > 0) {
            writeToCustomPath(localPath.trim(), line);
        }
    }

    /** Запись по произвольному пути (работает без ограничений на Android < 10,
     *  на Android 10+ — только внутри доступных директорий). */
    private static void writeToCustomPath(String filePath, String line) {
        try {
            File f = new File(filePath);
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileWriter fw = new FileWriter(f, true);
            fw.write(line + "\n");
            fw.close();
        } catch (IOException ignored) {
        }
    }

    /** Путь к локальному файлу журнала всех подключений (приватный). */
    public static String getAllConnectionsPath(Context context) {
        File dir = context.getApplicationContext().getExternalFilesDir(null);
        return dir == null ? "недоступно" : new File(dir, ALL_CONN_FILE_NAME).getAbsolutePath();
    }


}
