# Real CPU inference smoke tests

Use a C++17 compiler, CMake/Ninja, and JDK 17+ on a local Linux workstation. Use the same extracted llama.cpp commit as the Android build (b6124 / 002cb1bb3345967fbe0fa7766c2d94c2da31ef45). Neither prompts nor output are sent to any server. The model file is external and not part of this source distribution.

From the College project root, set JAVA_HOME, ANDROID_JAR (Android API 35 android.jar), LLAMA (pinned llama.cpp source), and both paths MODEL_LIGHT and MODEL_QUALITY (verified official GGUF files from the app's catalogue). Then run:

    cmake -S app/src/main/cpp -B /tmp/college-native-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DLLAMA_CPP_SOURCE_DIR="$LLAMA"
    cmake --build /tmp/college-native-host --target college_ai -j2
    mkdir -p /tmp/college-native-classes
    javac -encoding UTF-8 -cp "$ANDROID_JAR" -d /tmp/college-native-classes app/src/main/java/com/toha/college/{LocalAi,AiStudyPrompts}.java tests/ai/LocalAi{Smoke,QuizSmoke,HomeworkSmoke}.java
    java -Xcheck:jni -Djava.library.path=/tmp/college-native-host -cp "/tmp/college-native-classes:$ANDROID_JAR" com.toha.college.LocalAiSmoke "$MODEL_LIGHT"
    java -Xcheck:jni -Djava.library.path=/tmp/college-native-host -cp "/tmp/college-native-classes:$ANDROID_JAR" com.toha.college.LocalAiSmoke "$MODEL_QUALITY" short
    java -Djava.library.path=/tmp/college-native-host -cp "/tmp/college-native-classes:$ANDROID_JAR" com.toha.college.LocalAiQuizSmoke "$MODEL_QUALITY"
    java -Djava.library.path=/tmp/college-native-host -cp "/tmp/college-native-classes:$ANDROID_JAR" com.toha.college.LocalAiHomeworkSmoke "$MODEL_QUALITY"

On a headless Linux machine with a Java runtime but no bundled JNI headers, set COLLEGE_JNI_INCLUDE in CMake to a directory containing a stand-alone compatible JNI header (Android NDK r28c sysroot/usr/include/jni.h also works). Never include the complete Android sysroot in a Linux host build. OpenJDK distributions without a javac launcher can use java -m jdk.compiler/com.sun.tools.javac.Main instead.

The smoke set exercises: native load; both weight sets; Cyrillic, partial tokens and multibyte emoji; incremental callbacks; stopped or oversized requests; non-existent model; quiz-card parsing using the application's real prompts; and a short homework exercise. Generation is sampled: exact wording can vary, and a passing test does not establish accuracy on other material. Host tests are not a benchmark for a Tecno phone.
