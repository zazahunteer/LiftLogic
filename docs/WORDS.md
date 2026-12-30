# Слова приложения

Одно понятие, одно слово. Короткая фраза лучше длинной. Английский текст главный, русский и иврит говорят то же самое.

| Понятие | Пишем | Не пишем |
| --- | --- | --- |
| Дни и упражнения на неделю | `Plan` | Program, Training strategy, Schedule |
| Настройки плана | `Plan settings` | Program preferences, Training setup |
| Кто меняет план | `Who changes your plan`: `Only me`, `LiftLogic can adjust it`, `Coach can suggest changes` | Program mode, locked, unlocked |
| Подходы, повторы и отдых | `Sets, reps and rest` | Prescription |
| Сколько еще повторов осталось | `Reps left`, подсказка `How many more could you do?` | RIR, Reserve |
| Одна тренировка | `Workout` | Session |
| Отдых, если свой не задан | `Usual rest`, `Use the usual rest` | Program default, inherited |
| Отдых одного дня | `Rest for this day` | Day default rest |
| Упражнения в центре внимания | `Focus exercises` | Lift priorities |
| Не предлагать | `Never suggest these` | Exercise exclusions |
| Расчетный максимум | `Estimated max` | Estimated 1RM, e1RM |
| Вес × повторы вместе | `Total weight` | Tonnage, Volume |
| Подходы за неделю по мышцам | `This week by muscle` | Weekly volume |
| Вопрос о самочувствии | `How do you feel?` | Check-in, Readiness |
| Ответ приложения на него | `Recovery` | Readiness |
| Лучшие результаты | `Records`, подпись `From a workout` или `Added by you` | Personal records, Strength records, PRs |
| Прошлые тренировки | `History` | Sessions, Log |
| Друзья и рейтинг | `Friends` | Group, Leaderboard |
| Тренер не настроен | `Coach is not ready yet`, кнопка `Set up` | AI provider isn't connected |
| Настройки тренера | `Coach settings` | My AI |
| Часы, весы и приложение еды | `Watch`, `Scale`, `Food diary` | Health source, provider |
| Состояние связи | `Not connected`, `Connected, waiting for data`, `Working, last data today 08:10` (только когда данные пришли) | Active, Enabled |
| Занятие из другого приложения | что это было (`Run`, `Swim`) и откуда пришло | External session |
| Вернуть | `Undo` | Restore, Revert |
| Как делать упражнение | `How to do it` | Technique, Instructions |
| Мышцы | `main`, `helps` | Primary, Secondary |
| Своя заметка к упражнению | `My note`, если её нет: `Add a note` | Comment, Memo, Remark |
| Короткий вариант на сегодня | `Less time today`, пометка `Short` | Quick workout, Express |
| План ждёт | `Pause`, действия `Pause the plan`, `End the pause` | Freeze, Vacation mode, Break |
| Копия в папке раз в неделю | `Weekly copy`, `Save a copy every week`, `Save now`, `Last copy` | Backup, Sync, Export |
| Подходы мышцы и цель на неделю | `None`, `Below target`, `On target`, `Above`; без цели `Less` и `More` | Undertrained, Overtrained, Weak, Good, Bad |
| Отчёты о падениях | `Crash reports`, переключатель `Send crash reports`, ответы `Send` и `Not now` | Diagnostics, Telemetry, Analytics |

Технические слова (ключ, token, Health Connect, provider) остаются только на своих экранах настроек: `Coach settings` и `Connections`. Там без них нельзя: человек ищет эти же слова на сайте сервиса или в настройках телефона.

## Правила

- Заголовок экрана совпадает со словом, по которому на него нажали.
- Кнопка начинается с глагола: `Start workout`, `Add exercise`.
- Без общих фраз. Причина веса говорит числами: `+2.5 kg: you did 10, 10, 10`.
- Нет данных: одна фраза и одно действие.
- Срок и число называются прямо: `Unfinished workout from 15 Nov`, а не `Old session`.

Проверка: `LanguageTest` следит, что все тексты есть на трех языках.
