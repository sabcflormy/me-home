package com.example.imnearhome;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Выполнение SSH-команд через JSch (com.github.mwiede fork) — чистая Java,
 * без единой внешней зависимости. Скомпилирован прямо из исходников на GitHub,
 * с лямбдами/method reference, вручную переписанными на анонимные классы
 * (dalvik-exchange неправильно обрабатывает invokedynamic).
 *
 * Набор алгоритмов согласования ограничен только тем, что реализовано в
 * пакете com.jcraft.jsch.jce (включён в сборку) — избегаем com.jcraft.jsch.bc
 * (исключена из сборки, там нужна BouncyCastle, которую негде взять без Maven).
 */
public class SshExecutor {

    public static class Result {
        public final boolean success;
        public final String output;
        public final String error;

        private Result(boolean success, String output, String error) {
            this.success = success;
            this.output = output;
            this.error = error;
        }

        static Result ok(String output) {
            return new Result(true, output, null);
        }

        public static Result fail(String error) {
            return new Result(false, null, error);
        }
    }

    /**
     * Безопасно оборачивает строку в одинарные кавычки для передачи как один
     * аргумент shell-команде, экранируя встречающиеся одинарные кавычки.
     * Используется, чтобы скрипт на роутере получал SSID аргументом ($1 в sh)
     * и мог вести себя по-разному в зависимости от того, какая сеть сработала.
     */
    public static String shellQuote(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private static final String SAFE_KEX =
            "diffie-hellman-group14-sha256,diffie-hellman-group14-sha1,"
                    + "diffie-hellman-group1-sha1,diffie-hellman-group-exchange-sha256,"
                    + "diffie-hellman-group-exchange-sha1,ecdh-sha2-nistp256,"
                    + "ecdh-sha2-nistp384,ecdh-sha2-nistp521";
    private static final String SAFE_HOSTKEY =
            "ssh-rsa,rsa-sha2-256,rsa-sha2-512,"
                    + "ecdsa-sha2-nistp256,ecdsa-sha2-nistp384,ecdsa-sha2-nistp521";
    private static final String SAFE_CIPHER =
            "aes128-ctr,aes192-ctr,aes256-ctr,aes128-cbc,aes192-cbc,aes256-cbc,"
                    + "aes128-gcm@openssh.com,aes256-gcm@openssh.com,3des-cbc";
    private static final String SAFE_MAC =
            "hmac-sha2-256,hmac-sha2-512,hmac-sha1,hmac-sha1-96,"
                    + "hmac-sha2-256-etm@openssh.com,hmac-sha2-512-etm@openssh.com";

    public static Result runCommand(String host, int port, String username, String password, String command) {
        Session session = null;
        ChannelExec channel = null;
        try {
            JSch jsch = new JSch();
            session = jsch.getSession(username, host, port);
            session.setPassword(password);
            session.setConfig("StrictHostKeyChecking", "no");
            session.setConfig("kex", SAFE_KEX);
            session.setConfig("server_host_key", SAFE_HOSTKEY);
            session.setConfig("cipher.s2c", SAFE_CIPHER);
            session.setConfig("cipher.c2s", SAFE_CIPHER);
            session.setConfig("mac.s2c", SAFE_MAC);
            session.setConfig("mac.c2s", SAFE_MAC);
            session.setConfig("compression.s2c", "none");
            session.setConfig("compression.c2s", "none");
            session.connect(8000);

            channel = (ChannelExec) session.openChannel("exec");
            channel.setCommand(command);
            channel.setInputStream(null);
            InputStream in = channel.getInputStream();
            channel.connect();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            long deadline = System.currentTimeMillis() + 8000;
            while (System.currentTimeMillis() < deadline) {
                while (in.available() > 0) {
                    int n = in.read(buf, 0, in.available());
                    if (n < 0) break;
                    out.write(buf, 0, n);
                }
                if (channel.isClosed()) break;
                Thread.sleep(50);
            }
            return Result.ok(out.toString("UTF-8"));
        } catch (Throwable t) {
            return Result.fail(t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            if (channel != null) channel.disconnect();
            if (session != null) session.disconnect();
        }
    }

    /**
     * Пробует адреса роутера по очереди (основной первым, дальше резервные),
     * пока один из них не ответит успешно. Если ни один не ответил —
     * возвращает Result.fail с перечислением того, что случилось на каждом
     * адресе (полезно для лога, чтобы понять, где именно затык).
     */
    public static Result runCommandWithFailover(CredentialsStore.RouterProfile router, String command) {
        if (router == null || router.addresses.isEmpty()) {
            return Result.fail("У роутера нет ни одного адреса");
        }
        StringBuilder failures = new StringBuilder();
        for (CredentialsStore.RouterAddress addr : router.addresses) {
            Result r = runCommand(addr.host, addr.port, router.username, router.password, command);
            if (r.success) {
                return r;
            }
            if (failures.length() > 0) failures.append(" | ");
            failures.append(addr.label).append(" (").append(addr.host).append(":").append(addr.port)
                    .append("): ").append(r.error);
        }
        return Result.fail("Ни один адрес не ответил. " + failures);
    }
}
