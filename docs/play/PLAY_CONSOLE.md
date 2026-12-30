# Google Play: черновики для Play Console

Ничего из этого не опубликовано. Тексты для Google даны по-английски, их можно копировать. Перед отправкой сверьтесь с формами в Play Console: Google иногда меняет вопросы.

## 1. Что подготовить вам

- [ ] Решить вопрос с `applicationId` ([RELEASE.md](../RELEASE.md), раздел 4). После публикации его не изменить.
- [ ] Почта для связи и адрес страницы политики приватности. Текст: [PRIVACY_POLICY.md](PRIVACY_POLICY.md), два места в скобках заполняете вы.
- [ ] Веб-страница или форма для удаления аккаунта без приложения. Google требует её вместе с удалением внутри приложения.
- [ ] Тестовый аккаунт с готовой историей для проверяющего (раздел App access).
- [ ] Для нового личного аккаунта разработчика Google может потребовать закрытый тест до выпуска. Точное условие будет написано в вашей Play Console.

## 2. Data safety

Общие ответы:

| Вопрос | Ответ | Почему |
|---|---|---|
| Does your app collect or share user data? | Yes | Аккаунт и тренировки хранятся в Firebase |
| Is all data encrypted in transit? | Yes | Только HTTPS, незашифрованная связь есть лишь в проверочной сборке |
| Can users request deletion? | Yes | Account & security > Your data и веб-страница |
| Ads or advertising id | No | Рекламы и аналитики нет |

Что собирается (везде цель **App functionality**, без рекламы и аналитики):

| Тип в форме | Что это у нас | Обязательно? |
|---|---|---|
| Personal info: Name, Email address | Имя и почта аккаунта | Да |
| Personal info: User IDs | Идентификатор Firebase | Да |
| Personal info: Other info | Год рождения, если человек его ввёл | Нет |
| Health and fitness: Health info | Введённые сон, самочувствие, боль, вес, замеры, питание и оценка готовности за день | Нет |
| Health and fitness: Fitness info | План, тренировки, подходы, рекорды | Да |
| Messages: Other in-app messages | Вопрос тренеру, когда человек сам включил AI | Нет |
| App info and performance: Other | Технические данные App Check и Play Integrity | Да |
| App info and performance: Crash logs | Место в коде, где приложение упало или зависло, модель телефона, версии Android и приложения. Только после согласия, выключено по умолчанию | Нет |
| Device or other IDs | Случайный номер установки (Firebase Installations, Crashlytics). Уходит вместе с отчётом о падении | Нет |

Не отмечать: Location, Contacts, Photos (фото профиля не покидает телефон), Audio (голос слушает программа телефона, приложение получает текст).

**Sharing.** Таблица группы и запрос к выбранному AI происходят по действию самого человека, после ясного экрана о том, что и кому уходит. По правилам Google это не считается sharing. Google как поставщик Firebase и Gemini считается обработчиком данных. Если вы включите сбор падений или другой сервис, эту таблицу нужно исправить до выпуска.

## 3. Health Connect

Форма: Policy > App content > Health apps. Категории: Activity and fitness, Nutrition and weight management, Sleep management.

| Permission | Text for the form |
|---|---|
| READ_SLEEP | LiftLogic compares last night's sleep with the user's usual sleep and shows it as part of a readiness score before a strength workout. |
| READ_RESTING_HEART_RATE | Compared with the user's own last 28 days as part of the readiness score. |
| READ_HEART_RATE_VARIABILITY | Compared with the user's own last 28 days as part of the readiness score. |
| READ_NUTRITION | Shows daily calories and macronutrients from the food app the user selects, so they do not have to type them again. |
| READ_WEIGHT | Imports scale readings into the user's weight chart when the user connects a scale. |
| READ_BODY_FAT | Shown in the measurements chart, marked as an estimate of the scale. |
| READ_LEAN_BODY_MASS | Shown in the measurements chart, marked as an estimate of the scale. |
| READ_HEART_RATE | Shows the average and the highest heart rate of a finished workout. Asked only when the user turns on "Heart rate in workouts". |
| READ_EXERCISE | Lists runs and other activities of other apps in the workout history, with the name of the app. Asked only when the user turns on "Runs and other activities". |
| WRITE_EXERCISE | Saves the name, start and end of finished workouts, so other apps the user allows can see them. Asked only when the user turns on "Share my workouts". |

Общий текст:

> LiftLogic is a strength training app. It reads Health Connect only while the user has the app open and only the types the user allows. Readings stay on the device: they are not uploaded, not sent to any AI provider, not used for advertising and not shared. Only the resulting daily readiness score, one number, is saved in the user's own account. The app writes only finished workouts (name, start and end), only after the user turns on "Share my workouts", and the user can remove them again. It gives no diagnosis or treatment advice. The app works fully without Health Connect.

## 4. Foreground service: specialUse

Policy > App content > Foreground service permissions. Google смотрит короткое видео: начать тренировку, записать подход, свернуть приложение, показать уведомление с отсчётом и сигнал в конце.

> The service runs the rest timer between two sets of a strength workout. The user starts it by saving a set and sees it at once in a notification with the remaining time, "+30 s" and "Skip". It lasts for one rest, usually one to five minutes, and stops by itself. The phone is normally locked or in a pocket at this time, and the user has to hear and feel the end of the rest to the second. If the work is deferred or interrupted, the user rests for the wrong time and the main function of the screen fails.
>
> No other type fits: nothing is played, no data is transferred, and there is no location, call or connected device. The health type needs a permission for body or motion sensors, and this timer reads none. An exact alarm would signal the end but could not show the countdown.

## 5. Страница в магазине

**Название (до 30 знаков):** LiftLogic: Strength Planner

**Краткое описание (до 80 знаков):**

- EN: Workout plan, weight for every set, rest timer and honest progress.
- RU: План тренировок, вес на каждый подход, таймер отдыха и честный прогресс.
- HE: תוכנית אימונים, משקל לכל סט, טיימר מנוחה ומעקב התקדמות אמיתי.

**Полное описание, EN:**

> LiftLogic helps you train with weights without a spreadsheet.
>
> • A plan for your goal, experience, days and time. Change any day, exercise, number of sets or rest.
> • A weight for every set, worked out from your own last workouts, with the reason next to it.
> • Log a set in a few taps, or say it.
> • A rest timer that keeps going with the screen off and tells you what comes next.
> • 85 exercises with technique and the muscles they work, and a replacement when a machine is busy.
> • Strength, volume and body measurements over time.
> • A recovery check before training: how you feel, how you slept and, if you allow it, data from Health Connect.
> • An optional AI coach that sees only the data you approve.
> • Works without the internet and saves to your account later.
>
> Kilograms and pounds. English, Russian and Hebrew. No ads.
>
> LiftLogic gives general training information and is not a medical app.

**Полное описание, RU:**

> LiftLogic помогает тренироваться с весами без таблиц и заметок.
>
> • План под вашу цель, опыт, дни и время. Можно изменить любой день, упражнение, число подходов и отдых.
> • Вес на каждый подход по вашим прошлым тренировкам, и рядом причина.
> • Подход записывается в несколько касаний или голосом.
> • Таймер отдыха идёт при выключенном экране и говорит, что дальше.
> • 85 упражнений с техникой и мышцами, замена, если тренажёр занят.
> • Сила, объём и измерения тела со временем.
> • Проверка восстановления перед тренировкой: самочувствие, сон и, если разрешите, данные Health Connect.
> • AI-тренер по желанию. Он видит только то, что вы разрешили.
> • Работает без интернета и сохраняет в аккаунт позже.
>
> Килограммы и фунты. Английский, русский и иврит. Без рекламы.
>
> LiftLogic даёт общую информацию о тренировках и не является медицинским приложением.

Описание на иврите сделайте вместе с человеком, для которого он родной: перевод приложения носителем языка ещё не проверен.

**Категория:** Health & Fitness. **Возраст:** заполните анкету IARC. Насилия, покупок и рекламы нет, люди видят друг у друга только имя и недельные числа группы.

## 6. Скриншоты

Телефон, не меньше 1080×1920, от 4 до 8 штук, для каждого языка свои. Только тестовые данные.

1. Today: тренировка дня и недельный календарь.
2. Тренировка: упражнение, цель и причина веса.
3. Запись подхода.
4. Таймер отдыха.
5. План недели.
6. Progress: график силы.
7. Упражнение: техника и мышцы.
8. Тренер: экран «что будет отправлено».

Ещё нужны значок 512×512 и картинка 1024×500.
