package com.example.imnearhome;

import java.io.DataOutputStream;
import java.io.InputStream;

/**
 * Выполнение команды локально на телефоне через root (su), без SSH и без
 * роутера вообще. Актуально для основного (рутованного) телефона —
 * см. TriggerRule.EXEC_LOCAL.
 *
 * Для безрутовых телефонов такого пути нет (Android без root не даёт
 * выполнять произвольные shell-команды от имени системы/другого приложения) —
 * этот класс рассчитан именно на рутованное устройство.
 */
public class LocalExecutor {

    public static SshExecutor.Result runCommand(String command) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec("su");
            DataOutputStream stdin = new DataOutputStream(process.getOutputStream());
            stdin.writeBytes(command + "\n");
            stdin.writeBytes("exit\n");
            stdin.flush();

            InputStream stdout = process.getInputStream();
            InputStream stderr = process.getErrorStream();

            java.io.ByteArrayOutputStream outBuf = new java.io.ByteArrayOutputStream();
            java.io.ByteArrayOutputStream errBuf = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1024];

            long deadline = System.currentTimeMillis() + 10000;
            boolean finished = false;
            while (System.currentTimeMillis() < deadline) {
                while (stdout.available() > 0) {
                    int n = stdout.read(buf, 0, stdout.available());
                    if (n > 0) outBuf.write(buf, 0, n);
                }
                while (stderr.available() > 0) {
                    int n = stderr.read(buf, 0, stderr.available());
                    if (n > 0) errBuf.write(buf, 0, n);
                }
                try {
                    int code = process.exitValue();
                    finished = true;
                    // Дочитываем то, что могло остаться в буферах после завершения.
                    while (stdout.available() > 0) {
                        int n = stdout.read(buf, 0, stdout.available());
                        if (n > 0) outBuf.write(buf, 0, n);
                    }
                    while (stderr.available() > 0) {
                        int n = stderr.read(buf, 0, stderr.available());
                        if (n > 0) errBuf.write(buf, 0, n);
                    }
                    if (code != 0) {
                        String err = errBuf.toString("UTF-8");
                        return SshExecutor.Result.fail("Код выхода " + code
                                + (err.length() > 0 ? ": " + err.trim() : " (нет root или команда завершилась с ошибкой)"));
                    }
                    return SshExecutor.Result.ok(outBuf.toString("UTF-8"));
                } catch (IllegalThreadStateException stillRunning) {
                    Thread.sleep(50);
                }
            }
            if (!finished) {
                process.destroy();
                return SshExecutor.Result.fail("Локальная команда не завершилась за 10 секунд (таймаут)");
            }
            return SshExecutor.Result.ok(outBuf.toString("UTF-8"));
        } catch (Throwable t) {
            return SshExecutor.Result.fail(t.getClass().getSimpleName() + ": " + t.getMessage()
                    + " — вероятно, нет root-доступа или в su отказано");
        } finally {
            if (process != null) process.destroy();
        }
    }
}
