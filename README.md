# The Gazette

The Gazette — мобільний застосунок для читання актуальних світових новин у стилі класичної газети (Android, Kotlin, Jetpack Compose) і власний сервер новин (Ktor + SQLite).

## Можливості

- **Головна:** живі новини за рубриками «Головна», «Світ», «Економіка», «Інновації», «Наука», «Культура», «Спорт». Стрічку можна оновити жестом униз.
- **Світ:** інтерактивна карта. Дотик до країни підсвічує її бордовим і показує кількість свіжих новин та головний заголовок. Кнопка «Read Dispatches →» відкриває всі новини країни, а лупа відкриває пошук країни за назвою.
- **Стаття:** заголовок, автор, дата, буквиця, уривок тексту, перехід на першоджерело, кнопка «Поділитися», додавання в закладки, коментарі.
- **Збережене:** архів закладок із фільтром за темами. Збережені статті доступні офлайн.
- **Профіль:** ім'я та пошта, сповіщення про головні новини (WorkManager), мова (English / Українська, за замовчуванням English), тема (системна / світла / темна), очищення кешу.
- **Пошук** новин за ключовими словами (меню ☰ або лупа на головній).

## Структура

```
TheGazette/
├── app/                                   — Android-застосунок
│   └── src/main/java/com/example/thegazette/
│       ├── GazetteApp.kt                  — Application + контейнер залежностей
│       ├── MainActivity.kt                — тема, мова, нижнє меню, навігація
│       ├── data/
│       │   ├── model/Models.kt            — DTO, доменні моделі, рубрики, мови
│       │   ├── remote/GazetteApiService   — Retrofit API сервера
│       │   ├── local/                     — Room: статті, стрічки, текст, закладки, коментарі
│       │   ├── settings/                  — DataStore: тема, мова, профіль, сповіщення
│       │   └── repository/NewsRepository  — єдине джерело даних (мережа → Room → UI)
│       ├── work/NewsCheckWorker.kt        — фонова перевірка головної новини
│       └── ui/
│           ├── screens/                   — екрани (Front, World, Article, Archives, Account, Search, Country)
│           ├── viewmodel/ViewModels.kt    — ViewModel-і всіх екранів
│           ├── map/WorldMapData.kt        — векторна карта по країнах, пошук країни за дотиком
│           ├── components/                — спільні елементи (фото, стани, діалоги)
│           ├── util/Localization.kt       — перемикання мови, назви країн, формат дат
│           └── theme/                     — кольори, шрифт Unbounded, світла/темна тема
│       res/values, res/values-uk          — рядки англійською та українською
│       res/raw/world_map_paths.txt        — контури країн (ISO-код → path)
└── server/                                — сервер (Ktor), окрема Gradle-збірка
    └── src/main/kotlin/com/example/thegazette/server/
        ├── Application.kt                 — запуск, плагіни, залежності
        ├── routes/Routes.kt               — REST API
        ├── news/                          — джерела новин, агрегатор, витяг тексту
        ├── db/                            — SQLite: схема, статті/стрічки, коментарі
        └── model/Models.kt                — моделі та DTO
```

## Як запустити

### 1. Сервер

У терміналі Android Studio, з кореня проєкту:

```
gradlew.bat :server:run          (Windows)
./gradlew :server:run            (macOS / Linux)
```

Сервер стартує на `http://localhost:8095`. Перевірка: відкрийте у браузері `http://localhost:8095/health` і `http://localhost:8095/api/v1/articles?lang=en`.

Тести сервера запускаються командою `gradlew.bat :server:test`.

Змінні середовища (необов'язкові): `PORT` (8095), `DB_PATH` (gazette.db), `CACHE_TTL_MINUTES` (10).

### 2. Застосунок

- **Емулятор:** просто запустіть `app`. Емулятор звертається до комп'ютера за адресою `http://10.0.2.2:8095/` (вже налаштовано).
- **Реальний телефон** (у тій самій Wi-Fi мережі): додайте в `gradle.properties` рядок з IP вашого комп'ютера і перезберіть застосунок:
  ```
  gazette.serverUrl=http://192.168.0.10:8095/
  ```
  Також дозвольте Java у брандмауері Windows для приватних мереж.

### 3. Розгортання сервера в Docker

```
docker build -f server/Dockerfile -t gazette-server .
docker run -p 8095:8095 -v gazette-data:/data gazette-server
```

## Джерела новин (сторонні сервіси)

| Джерело | Що дає | Мови |
|---|---|---|
| Google News RSS | актуальні заголовки за рубриками, за країною (`"Назва країни" when:2d`) і пошук | en, uk |
| BBC News RSS | рубрики з фотографіями та прямими посиланнями | en (+ BBC News Україна) |
| GDELT DOC 2.0 API | світовий моніторинг ЗМІ: новини країни з ілюстраціями | en, uk |

Сервер опитує джерела паралельно, відкидає новини старші за 7 днів, прибирає дублікати (у дубля перевага у версії з фото) і кешує результат у SQLite на 10 хвилин. GDELT обмежує частоту до 1 запиту на 5 секунд, тож його відповіді, які запізнюються, домерджуються у стрічку у фоні. Текст статті витягується з першоджерела під час першого відкриття: зберігається лише уривок до 8 абзаців, а повна стаття відкривається кнопкою «Read the full story».

API-ключі не потрібні.

## REST API

| Метод | Шлях | Опис |
|---|---|---|
| GET | `/health` | стан сервера |
| GET | `/api/v1/articles?category=front&lang=en&refresh=false` | стрічка рубрики (`front, world, commerce, innovations, science, culture, sports`) |
| GET | `/api/v1/articles/{id}` | стаття з уривком тексту |
| GET | `/api/v1/countries?lang=uk` | країни карти з локалізованими назвами |
| GET | `/api/v1/countries/{ISO}/articles?lang=en` | актуальні новини країни |
| GET | `/api/v1/search?q=...&lang=en` | пошук новин |
| GET | `/api/v1/articles/{id}/comments` | коментарі |
| POST | `/api/v1/articles/{id}/comments` | новий коментар `{"userId","userName","text"}` |
| DELETE | `/api/v1/comments/{id}?userId=...` | видалити свій коментар |

## Відповідність розділам курсової

| Розділ | Де в коді |
|---|---|
| 1. Діаграми компонентів, взаємодії, класів | пояснювальна записка, розділ 1 |
| 2. Структура меню | `MainActivity.kt` (нижнє меню + стек екранів), меню ☰ у `GazetteTopAppBar` |
| 3. Розміщення та стилізація UI | `ui/screens`, `ui/theme`, `ui/components` |
| 4. Моделі даних | `data/model/Models.kt`, `data/local/NewsEntities.kt`, `server/.../model/Models.kt` |
| 5. Отримання та оновлення даних | `NewsRepository`, ViewModel-і, pull-to-refresh, `NewsCheckWorker` |
| 6. База даних | Room `AppDatabase` (застосунок), SQLite `GazetteDatabase` (сервер) |
| 7. Сторонні сервіси | Google News RSS, BBC RSS, GDELT (`server/.../news/NewsProviders.kt`), Coil, WorkManager |
| 8. Серверна архітектура | `server/` (Ktor, шари routes → service → store), Dockerfile |
| 9. Обробка запитів і робота з БД на сервері | `routes/Routes.kt`, `news/NewsService.kt`, `db/*Store.kt` |
| 10. Тестування та налаштування на сервері | `server/src/test` (API + розбір джерел), `app/src/test`, Dockerfile, змінні середовища |
