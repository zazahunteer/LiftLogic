# Как включить встроенного тренера

Со 2 ноября 2026 Firebase требует App Check для AI Logic во всех проектах. Приложение без App Check получает ответ `403 PERMISSION_DENIED`. В коде App Check уже подключён, осталась настройка в консоли. Проект: `madaimahshev`.

## 1. Проверка на своём телефоне (debug-сборка)

1. Запустите debug-сборку из Android Studio.
2. В Logcat найдите строку `DebugAppCheckProvider`. В ней напечатан debug token.
3. Откройте Firebase Console > Security > App Check > Apps. У приложения `com.liftlogic.app` нажмите три точки > Manage debug tokens > Add, вставьте token и сохраните.
4. В приложении откройте Coach > Chat и задайте вопрос. Должен прийти живой ответ.

Token никому не отправляйте и не вставляйте в код. Если он попал наружу, удалите его там же.

## 2. Release-сборка (Play Integrity)

1. Play Console > приложение > Release > App integrity > Play Integrity API > Link Cloud project: выберите проект `madaimahshev`. Нужна роль Owner.
2. Firebase Console > Security > App Check > Apps > `com.liftlogic.app` > Play Integrity: вставьте SHA-256 сертификата, которым подписана release-сборка.
3. Если приложение ставится не только из Google Play, откройте там же advanced settings:
   - только Google Play: `PLAY_RECOGNIZED` и `LICENSED` обязательны;
   - Google Play и другие источники: обязателен только `PLAY_RECOGNIZED`;
   - только другие источники: оба не обязательны, минимальный уровень Device integrity.

## 3. Enforcement

Для AI Logic Firebase включил его сам. Проверить: Security > App Check > APIs > Firebase AI Logic. Там его можно временно перевести в `Unenforced`, но только до 21 января 2027, потом Firebase включит его снова и выключить будет нельзя.

Для Firestore и Authentication enforcement не включайте, пока release-сборка не начнёт получать token: иначе приложение потеряет доступ к данным.

## 4. Смена модели без новой версии

Сейчас в приложении записана `gemini-3.8-flash`. Чтобы сменить её:

1. Опубликуйте `firestore.rules` из этого репозитория (там появилось чтение `config`).
2. В Firestore создайте документ `config/ai` с полем `model` (string), например `gemini-3.8-flash`.

Приложение читает документ не чаще раза в день. Если документа нет или имя странное, остаётся записанная модель. Модель должна поддерживать thinking level `LOW`.

Источники: [App Check для AI Logic](https://firebase.google.com/docs/ai-logic/app-check), [модели](https://firebase.google.com/docs/ai-logic/models), [Play Integrity](https://firebase.google.com/docs/app-check/android/play-integrity-provider), [thinking](https://firebase.google.com/docs/ai-logic/thinking).
