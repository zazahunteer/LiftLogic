# Подпись, вход через Google и сборка для людей

Всё в этом файле делаете вы: пароли, ключи и консоли доступны только вам. Пароли никому не отправляйте и не вставляйте в чат, в код и в git.

## 1. Создать ключ подписи (один раз)

Android принимает обновление, только если оно подписано тем же ключом, что и прошлая версия. Поэтому ключ создаётся один раз и хранится всё время, пока живёт приложение.

1. Android Studio > **Build** > **Generate Signed App Bundle or APK** > **Android App Bundle** > **Next**.
2. Под полем **Key store path** нажмите **Create new**.
3. **Key store path**: папка вне проекта, например `Документы\keys\liftlogic-upload.jks`. В папке проекта ключ хранить не нужно.
4. Придумайте длинный пароль, **Alias** `upload`, **Validity** 25 лет или больше. В поле имени достаточно написать LiftLogic.
5. Нажмите **OK**, выберите вариант **release** и **Create**.

### Где хранить копию

- Сам файл `.jks`: минимум две копии в разных местах, например флешка дома и личное облако.
- Пароль и alias: в менеджере паролей, отдельно от файла.
- Проверка: раз в несколько месяцев откройте копию командой из раздела 2. Если она спрашивает пароль и печатает сертификат, копия живая.

### Если ключ потерян

- **С Google Play и Play App Signing** (включён для новых приложений): Google хранит главный ключ сам, а у вас ключ загрузки. Потерянный ключ загрузки можно заменить в Play Console > App integrity.
- **Только APK с GitHub**: заменить ключ нельзя. Людям придётся удалить приложение и поставить новое, поэтому копия обязательна.

## 2. Вход через Google: SHA-1, SHA-256 и web client id

Google отвечает только приложению, подпись которого вы записали в Firebase. Подписей несколько, потому что debug-сборку, вашу release-сборку и сборку из Google Play подписывают разные ключи.

1. Подпись debug-сборки. В терминале Android Studio:

   ```
   keytool -list -v -alias androiddebugkey -keystore "%USERPROFILE%\.android\debug.keystore"
   ```

   Пароль стандартный, `android`: этот ключ есть в каждой Android Studio и ничего не защищает.
2. Подпись вашей release-сборки (пароль введёте сами):

   ```
   keytool -list -v -alias upload -keystore "ПУТЬ\liftlogic-upload.jks"
   ```

3. Подпись Google Play, если будете публиковать: Play Console > приложение > App integrity > App signing key certificate.
4. Из каждого пункта возьмите строки **SHA1** и **SHA256**. Firebase Console > шестерёнка > **Project settings** > **Your apps** > `com.liftlogic.app` > **Add fingerprint**. Добавьте все.
5. Firebase Console > **Authentication** > **Sign-in method** > **Google** > **Enable**, выберите почту поддержки, **Save**.
6. Там же, в **Project settings**, скачайте новый `google-services.json` и замените файл `app/google-services.json`. Проверьте, что `project_id` в нём `madaimahshev`. В git этот файл не попадает.

Web client id отдельно вписывать не нужно. После шага 5 он появляется внутри `google-services.json`, и сборка берёт его оттуда. Если его нет, кнопка Google честно пишет, что вход ещё не настроен.

SHA-256 release-сборки нужен ещё раз для встроенного AI: [AI_SETUP.md](AI_SETUP.md), раздел 2.

### Что проверить на телефоне

- [ ] Новый человек: **Continue with Google** > выбрать аккаунт > вопросы о тренировках.
- [ ] Повторный вход: выйти, войти тем же аккаунтом, история на месте.
- [ ] Отмена: закрыть окно выбора аккаунта. Приложение остаётся на экране входа без ошибки.
- [ ] Связывание: войти по почте, Account & security > Sign-in methods > связать Google. Потом выйти и войти через Google: это тот же аккаунт.
- [ ] Почта уже занята: войти через Google с почтой, для которой есть пароль. Приложение просит сначала войти паролем и не создаёт второй аккаунт.

## 3. Собрать

- Для Google Play: **Generate Signed App Bundle or APK** > Android App Bundle > release. Получится файл `.aab`.
- Для GitHub: там же **APK** > release.
- К каждой выпущенной версии сохраните `app/build/outputs/mapping/release/mapping.txt`. R8 переименовывает код, и без этого файла отчёт о падении не прочитать.
- Если есть `app/google-services.json`, сборка release сама отправляет `mapping.txt` в Crashlytics вашего проекта, поэтому ей нужен интернет. Для проверки без отправки: `gradlew.bat assembleRelease -x :app:uploadCrashlyticsMappingFileRelease`.
- Перед следующей версией увеличьте `versionCode` в `app/build.gradle.kts`: Google Play не принимает одно число дважды.

## 4. Порядок перед первым выпуском

1. Решить, оставлять ли `applicationId` `com.liftlogic.app`. После публикации его изменить нельзя, а у школьной копии он такой же, поэтому на одном телефоне они заменяют друг друга.
2. Опубликовать правила базы: [FIRESTORE_RULES.md](FIRESTORE_RULES.md).
3. Включить App Check для AI: [AI_SETUP.md](AI_SETUP.md).
4. Пройти чеклист из раздела 2 на подписанной release-сборке.
