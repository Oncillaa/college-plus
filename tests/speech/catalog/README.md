# Каталог моделей: быстрая проверка

Запускается локально без Android-устройства, сети или загрузки весов. Для сборки нужны JDK 17+ и Bash. Исходная реализация VoiceModels из Android-приложения использует небольшой тестовый Context и ContentResolver только для этого теста. Заглушки не попадают в APK.

Из корня проекта:

    dst="$(mktemp -d)"
    javac -encoding UTF-8 -d "$dst" $(find tests/speech/catalog -name '*.java') app/src/main/java/com/toha/college/VoiceModels.java
    java -cp "$dst" com.toha.college.VoiceQA

Проверяет метки установки, длину и SHA-256, отмену, очистку незавершённых файлов, правильный URI выбора и ограничение ссылок доверенными HTTPS-доменами.
