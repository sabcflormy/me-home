package com.example.imnearhome;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;

import java.io.ByteArrayInputStream;

/**
 * Дозапись строки в конец удалённого файла по SFTP (используя тот же JSch,
 * что и обычные SSH-команды). Перебирает адреса роутера так же, как
 * SshExecutor.runCommandWithFailover — если основной адрес недоступен,
 * пробует резервные.
 */
public class SftpUploader {

    public static SshExecutor.Result appendLine(CredentialsStore.RouterProfile router, String remotePath, String line) {
        if (router == null || router.addresses.isEmpty()) {
            return SshExecutor.Result.fail("У роутера для SFTP нет ни одного адреса");
        }
        StringBuilder failures = new StringBuilder();
        for (CredentialsStore.RouterAddress addr : router.addresses) {
            SshExecutor.Result r = appendLineTo(addr.host, addr.port, router.username, router.password, remotePath, line);
            if (r.success) return r;
            if (failures.length() > 0) failures.append(" | ");
            failures.append(addr.label).append(": ").append(r.error);
        }
        return SshExecutor.Result.fail("SFTP: ни один адрес не ответил. " + failures);
    }

    private static SshExecutor.Result appendLineTo(String host, int port, String username, String password,
                                                     String remotePath, String line) {
        Session session = null;
        ChannelSftp sftp = null;
        try {
            JSch jsch = new JSch();
            session = jsch.getSession(username, host, port);
            session.setPassword(password);
            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(8000);

            sftp = (ChannelSftp) session.openChannel("sftp");
            sftp.connect(8000);

            byte[] data = (line + "\n").getBytes("UTF-8");
            sftp.put(new ByteArrayInputStream(data), remotePath, ChannelSftp.APPEND);

            return SshExecutor.Result.ok("Дописано в " + remotePath + " на " + host);
        } catch (Throwable t) {
            return SshExecutor.Result.fail(t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            if (sftp != null) sftp.disconnect();
            if (session != null) session.disconnect();
        }
    }
}
