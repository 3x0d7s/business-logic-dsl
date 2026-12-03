# business-logic-dsl: контекст для Claude Code

Магістерська робота Криштофа Юрія (НЛТУ України, кафедра комп'ютерних наук, керівник Процик Ю.С.):
«Проєктування та реалізація предметно-орієнтованої мови для декларативної конфігурації бізнес-логіки
вебзастосунків на базі Spring Boot». Це продовження курсової (версія 3.2), де була бібліотека v1.

**Спілкуйся з автором українською.** Код, коміти та README пиши англійською, як заведено в репо.

## Правила роботи

- Нові зміни роби лише в **окремих гілках** (або git worktree). Не комітити в `master`, нічого не пушити без прохання.
- `.docx` (записка, звіти) змінюй **лише в копіях** з новою назвою. Оригінали не чіпати.
- Перед твердженням «працює» запусти тести (`mvn clean test`). Для інтеграцій спершу встанови бібліотеку:
  `mvn -f D:\IDEAprojects\business-logic-dsl\pom.xml install`.
- Репозиторії на Windows із `core.autocrlf`, у робочих файлах CRLF. Не перетворюй цілі файли на LF.
- Усе, що описується в записці, має реально працювати й бути покрите тестом. У курсовій були розбіжності
  між текстом і кодом (див. нижче), їх повторювати не можна.

## Репозиторії

| Що | Шлях | Гілка | Стан |
|---|---|---|---|
| Бібліотека (основна копія) | `D:\IDEAprojects\business-logic-dsl` | `feature/master-thesis-analysis` | v2 готова, 73 тести; зміни ще не закомічені автором |
| Gym API (мікросервіси, Spring Boot 3.4) | worktree `D:\IDEAprojects\gym-dsl-integration` від `D:\IDEAprojects\specialization-course-gym-project.git` | `feature/dsl-integration` | інтеграція готова (див. нижче); не закомічено |
| Travel Agency (моноліт) | `F:\home\kyut\my-dev-projects\travel-agency-final-project-task-root\travel-agency-final-project-task2-dsl-integration-dev` | dsl-integration-dev | на бібліотеці v1, **треба оновити до v2** |
| Ordo API (Kanban, WebSocket) | `F:\home\kyut\my-dev-projects\ordo-dsl-integration-dev` | dsl/ordo-integration | на v1; **`ordo-rules.dsl` у v1 не завантажується** (виклики методів в умовах) |
| Стара копія бібліотеки | `F:\home\kyut\my-dev-projects\business-logic-dsl` | `immutable-impl-dev` | застаріла, не використовувати; `master-thesis-dsl-v2.patch` там можна видалити |

GitHub: `3x0d7s/business-logic-dsl`, `3x0d7s/travel-agency-final-project-task2`, `3x0d7s/ordo-api`.

## Що є в бібліотеці v2 (докладно: README.md, docs/master-thesis-notes.md)

- **Граматика v2** (`src/main/antlr4/.../BusinessLogicDsl.g4`): `context {…}` (схема типів), `priority`, `description`,
  `stop`, `and/or/not`, дужки, арифметика, `in [...]`, доступ до властивостей, дозволений список методів,
  `set #x = expr` (рішення), `test … given … expect … with …` (вбудовані тести), коментарі.
  Файли v1 (Travel, Ordo) парсяться без змін (`src/test/resources/compat`).
- **Власний інтерпретатор-пісочниця** `expr/ExpressionEvaluator` замість сирого SpEL (`SpelCondition` переведено на
  `SimpleEvaluationContext`).
- **Статичний аналізатор** `analysis/RuleSetAnalyzer` (головна наукова новизна): типи, біни й методи дій,
  DEAD_RULE, UNREACHABLE_RULE, CONFLICT (з контрприкладом, перевіреним інтерпретатором), DUPLICATE_RULE.
  Метод: абстрактна інтерпретація, ДНФ над інтервалами й множинами значень (`analysis/logic`), та «ефективна
  умова» правила `cond ∧ ¬cond(Sᵢ)` для старших правил зі `stop`. DEAD та UNREACHABLE знаходяться без хибних тривог.
- **Рушій:** пріоритети, `stop`, `FIRST_MATCH`, ізоляція помилок, `FAIL_FAST`, guard-режим `engine.enforce(ctx)`
  (доменний виняток доходить до сервісу без обгортки), `explain` (траса кожної підумови), `simulate` (сухий прогін).
- **Життєвий цикл:** parse, analyze, compile, embedded tests, activate. `VersionedRuleRegistry` (історія, SHA-256,
  `rollback`). Некоректний файл ніколи не замінює активні правила.
- **Інструменти:** `cli/DslLint`, приклад `example/PricingExample` (test sources, домен Travel Agency, чернетка з трьома
  навмисними дефектами), бенчмарк `bench/EngineBenchmark`.

## Інтеграція в Gym API (зразок для інших проєктів)

- `service/GymBusinessPolicy` — порт; `service/impl/DefaultGymBusinessPolicy` — старий імперативний код («до»);
  `rules/DslGymBusinessPolicy` — декларативна версія («після»). Перемикач `gym.rules.enabled`.
- `rules/gym-rules.dsl`: активність учасників тренування, скасування лише майбутніх тренувань, блокування входу
  (`set #blockMinutes = 5`); 8 вбудованих тестів.
- `/actuator/businessrules` (status, check, reload, rollback, simulate). Окремий REST-контролер **не додавати**:
  `OpenApiContractTest` звіряє точний перелік операцій API.
- Тести: `rules/GymRulesTest`, `GymServicesWithDslRulesTest`, `GymRulesConfigurationTest`. Наявні
  `TrainingServiceImplTest`, `LoginAttemptServiceTest` проходять без змін.
- **Відкрите питання:** Docker-збірка gym-api не знайде `dev.kyut:business-logic-dsl:2.0-SNAPSHOT` (немає в Maven Central).
  Варіанти: JitPack із GitHub або збірка бібліотеки в Dockerfile. Рішення за автором.

## Що лишилось зробити (по порядку)

1. Автору: переглянути й закомітити зміни в бібліотеці та gym; прогнати повний `mvn test` у gym (з Testcontainers).
2. **Ordo → v2** (`/upgrade-integration ordo`): виправити завантаження, додати `context` і `test`, розібратися з двома
   CONFLICT від аналізатора (сповіщення). Для записки це найсильніший приклад: аналізатор знайшов проблему в реальному проєкті.
3. **Travel Agency → v2** (`/upgrade-integration travel`): перенести поріг `1500` з `DslEventListener` у правило
   `#voucherPrice >= 1500`, додати check/explain/rollback.
4. Вирішити питання Docker для gym.
5. Заміри для розділу 4 на ПК автора (`/benchmark`), підсумкова таблиця по трьох проєктах.
6. Записка (`/thesis-section`). Розділи 1–3 не залежать від інтеграцій.

## Відомі розбіжності курсової (не повторювати в магістерській)

- Розділ 4.4: «9 правил Ordo працюють», хоча v1 файл не завантажувала.
- Формула 3.6 і V_T містять ∧/∨, а граматика v1 їх не мала. У v2 вони реально є.
- Таблиця 4.1 каже «5 хв», висновки — «15 хв». Замінити вимірюваннями.
- Висновки розділу 3 згадують O(L) без виведення. Оцінки складності є в docs/master-thesis-notes.md, розділ 3.7.

## Матеріали роботи

Документи (курсова 3.2, чернетка записки, методичка ОК3.02, тези) лежать у Project на claude.ai, а Claude Code
їх **не бачить**. Щоб працювати з ними тут, поклади копії в `docs/thesis/` (чи комітити їх, вирішує автор;
якщо ні, додай теку в `.gitignore`). Нотатки до записки: `docs/master-thesis-notes.md`.

Методичка ОК3.02 рекомендує апробацію (тези або стаття), а записка має розділи: стан проблемної області;
інформаційне та математичне забезпечення; програмне та технічне забезпечення; висновки.
Титулка й завдання в чернетці записки скопійовані з бакалаврської (рівень, рік, календарний план, керівник,
спеціальність 122 замість F3): виправити.

## Збірка й перевірка

```
mvn clean test                                   # бібліотека, 73 тести
mvn install                                      # для інтеграцій
mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=dev.kyut.dsl.example.PricingExample
mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=dev.kyut.dsl.bench.EngineBenchmark
mvn -q compile exec:java -Dexec.mainClass=dev.kyut.dsl.cli.DslLint -Dexec.args="шлях\до\rules.dsl"
```
