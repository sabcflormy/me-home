# Me home

Android-приложение для домашней автоматизации: при подключении телефона к
заданной домашней Wi-Fi сети приложение подключается по SSH к OpenWrt-роутеру
и выполняет заданную команду/скрипт (Wake-on-LAN, уведомление и т.п.).

## Как собрано

Собрано без Gradle, без Android Studio, без доступа к Maven Central/Google
Maven и без Android NDK — всё это оказалось недоступно в песочнице, где
собирался проект. Вместо этого:

- **javac** (обычный OpenJDK) вместо Android Studio
- **aapt** + **dalvik-exchange** (аналог классического `dx`) + **zipalign** +
  **apksigner** — взяты из пакетов Ubuntu (`android-sdk-platform-23`,
  `aapt`, `dalvik-exchange` и т.д.), а не из официального Android SDK
- **JSch** (форк `com.github.mwiede/jsch`) вместо `sshj` — чистая Java без
  внешних зависимостей, скомпилирована прямо из исходников GitHub
- Обычный **Java** вместо Kotlin (нет доступного компилятора Kotlin)
- Обычный Android SDK вместо AndroidX (Maven недоступен)

### Важные технические детали, если будете продолжать в другом окружении

1. **minSdkVersion/targetSdkVersion = 26**, не ниже — JSch использует лямбды
   и default-методы интерфейсов, для дексации нужен `--min-sdk-version=26`.
2. **В JSch вручную переписаны лямбды/method reference на анонимные классы**
   в файлах `Session.java`, `ChannelExec.java`, `ChannelShell.java`,
   `ChannelSubsystem.java`, `ChannelDirectTCPIP.java`, `PortWatcher.java`,
   `SignatureWrapper.java`, `KeyPairECDSA.java` — старый dex-инструмент
   (`dalvik-exchange`) неправильно обрабатывает `invokedynamic`, из-за чего
   было `NoSuchMethodError: LambdaMetafactory.metafactory`. Если будете
   собирать через нормальный Gradle/D8 — это ограничение можно снять и
   использовать оригинальный JSch как есть.
3. **Пакет `com.jcraft.jsch.bc`** (интеграция с BouncyCastle) **исключён** —
   BouncyCastle негде было взять без Maven. Из-за этого в `SshExecutor`
   набор алгоритмов SSH явно ограничен только тем, что реализовано в
   `com.jcraft.jsch.jce` (см. `SAFE_KEX/SAFE_HOSTKEY/SAFE_CIPHER/SAFE_MAC`).
   При сборке через нормальный Gradle с доступной BouncyCastle это
   ограничение тоже можно снять.
4. Иконка (`res/mipmap-*/ic_launcher.png`) была без настоящей альфа-прозрачности
   в исходном файле — вместо неё использовался хромакей чистым зелёным
   (0,255,0), вырезанный вручную (см. историю проекта).

### Если у вас есть нормальный Gradle/Android Studio

Скорее всего лучше **не наследовать эти ограничения**, а:
- вернуться на Kotlin + AndroidX, если удобнее
- использовать `sshj` или обычный (не пропатченный) JSch через Maven
- собирать нормальным Gradle-плагином (D8 сам всё правильно продексует)

Вся логика (Wi-Fi detection, шифрование пароля через Android Keystore,
структура экранов) переносится без изменений — специфичны только детали
сборки, перечисленные выше.

## Структура экранов

- `MainMenuActivity` — главный экран/меню, общий статус, переходы
- `PermissionsActivity` — разрешения, автозапуск, самопроверка готовности
- `RouterRulesActivity` — настройки роутера, правила SSID → команда
- `LogActivity` — журнал событий
- `HomeAutomationService` — foreground-сервis, слежение за Wi-Fi, выполнение
  команд, очередь повторных попыток при отсутствии интернета
- `CredentialsStore` — хранение конфигурации (пароль шифруется через
  Android Keystore)
- `SshExecutor` — обёртка над JSch
- `Logger` — журнал в приватную папку приложения + попытка записи в
  публичную `Documents/MeHome.txt` через MediaStore (Android 10+)
- `BootReceiver` — перезапуск службы после перезагрузки телефона
