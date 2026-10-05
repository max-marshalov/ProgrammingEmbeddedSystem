# ProgrammingEmbeddedSystem

Репозиторий, в котором разработку ведут вместе человек и AI-агент. Чтобы это не
превращалось в кашу, здесь жёстко разделено, кто какие папки пишет, и лежит
собственный набор скиллов для агента — `agents-workflow/`.

Если ты здесь впервые: прочитай раздел «Кто что пишет», это самое важное.
Остальное — по мере надобности.

---

## Быстрый старт

```bash
git clone git@github.com:max-marshalov/ProgrammingEmbeddedSystem.git
cd ProgrammingEmbeddedSystem

# 1. подтянуть сабмодули (вендорные скиллы и SDK_cLAB)
git submodule update --init --recursive

# 2. скачать настоящие PDF, а не их LFS-указатели
git lfs install
git lfs pull

# 3. разложить вендорные скиллы в общий каталог skills/
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py vendor link

# 4. сделать скиллы видимыми для агентов
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py agents link
```

Проверить, что всё встало:

```bash
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py agents status
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py vendor status
git lfs ls-files | wc -l # ожидается 14
```

Шаги 3 и 4 делают локальные симлинки — они в `.gitignore` и в репозиторий не
попадают. Их надо повторять на каждой новой машине и после каждого обновления
сабмодулей. Это не разовая настройка проекта, это настройка твоей копии.

---

## Кто что пишет

Главное правило: **`docs/` — человеческая территория, всё остальное генерится
в процессе работы.**

### `docs/` — только человек

Сюда кладём исходные материалы: спецификации железа, описания языка, выгрузки
SDK, даташиты, ТЗ от заказчика. Это вход, а не выход.

**Агент не трогает `docs/`. Совсем.** Не редактирует, не переформатирует, не
«причёсывает», не дописывает и не удаляет. Может только читать — и цитировать со
ссылкой на файл и страницу. Если агенту кажется, что в документе ошибка, он
пишет об этом в ответе или в `specs/`, но сам файл оставляет как есть.

Причина простая: `docs/` — это первоисточник. Как только в него начинает писать
модель, мы теряем возможность отличить, что было в оригинале, а что
галлюцинация. Поправить документ в `docs/` может только человек.

### Папки, которые создаёт и ведёт агент

Их не надо заводить руками и не надо заполнять за агента — они появляются сами,
когда он работает по нужному скиллу. Если их нет, значит соответствующий скилл
ещё ни разу не отработал.

| Папка | Что внутри | Какой скилл её ведёт |
|---|---|---|
| `specs/` | планы изменений: задача, цели, не-цели, риски, критерии приёмки. Плюс индекс `spec.md` | `spec-workflow` |
| `adrs/` | Architecture Decision Records — почему система устроена именно так | `adr-audit` |
| `agent-memory/` | состояние сессий: контекст, выводы, итоги. Отсюда агент восстанавливается после перерыва | `agent-memory` |
| `research/` | прогоны ресёрча и итоговые отчёты с источниками | `deep-research`, `hyperresearch` |
| `knowledge-base/` | накопленная база фактов с карточками источников — её проверяют **до** похода в интернет | `deep-research` |
| `prompts/` | дословный архив запросов пользователя, по дням | `prompt-archive` |
| `.agents/context/` | долгоживущий контекст по темам: решения, находки, прогресс | `context-management` |
| `tasks/`, `TASKS.md` | брифы задач и реестр задач | `project-workflow`, `issue-workflow` |

Человеку в эти папки писать можно, но обычно не нужно — правь через агента,
иначе индексы (`spec.md`, `prompts/ROUTER.md`, `agent-memory/LATEST.md`)
разъедутся с содержимым.

### Служебное

| Путь | Что это |
|---|---|
| `AGENTS.md` | контракт для агента, корневой. Codex читает его напрямую |
| `CLAUDE.md` | указатель на `AGENTS.md` — Claude Code читает именно этот файл |
| `agents-workflow/` | набор скиллов и вендорные сабмодули (см. ниже) |
| `.claude/skills`, `.agents/skills` | симлинки, через которые агенты находят скиллы. Локальные, в git не едут |

---

## Исходники в `docs/vendor/`

Первоисточники, по которым проверяется документация: учебник, принципиальная
схема стенда, RM0090 с даташитами трёх MCU, даташиты I²C-периферии, спецификации
SD-карт и разъёма под них, спецификация OLED-модуля. Карта директории с назначением
каждого файла — в [`docs/vendor/README.md`](docs/vendor/README.md).

Все PDF хранятся с помощью **Git LFS**. Правило одно на весь репозиторий —
`*.pdf filter=lfs diff=lfs merge=lfs -text` в `.gitattributes`.

`docs/vendor/SDK_cLAB` — **сабмодуль**, который представляет собой сторонний проект под GPL-3.0, и лицензия у него своя. Обновляется отдельно:

```bash
git submodule update --remote -- docs/vendor/SDK_cLAB
```

---

## Как устроены скиллы

Скилл — это папка `agents-workflow/skills/<имя>/` с файлом `SKILL.md`: YAML-шапка
(`name`, `description`) плюс инструкции. Агент при старте видит только имя и
описание всех скиллов, а тело подгружает, когда скилл реально понадобился.

Отсюда главное следствие: **описание — это и есть маршрутизация.** Если скилл не
срабатывает там, где должен, чини сначала `description`, и только потом тело.

Точки входа:

- [`agents-workflow/skills/ROUTER.md`](agents-workflow/skills/ROUTER.md) — таблица «намерение → скилл»
- [`agents-workflow/skills/TREE.md`](agents-workflow/skills/TREE.md) — дерево: хабы и их ветки
- [`agents-workflow/skills/AUTHORING.md`](agents-workflow/skills/AUTHORING.md) — как писать свой скилл
- [`agents-workflow/skills/AGENT-COMPAT.md`](agents-workflow/skills/AGENT-COMPAT.md) — что поддерживает Claude Code, Codex, GLM
- [`agents-workflow/skills/VENDOR.md`](agents-workflow/skills/VENDOR.md) — вендорные наборы

### Свой скилл

Не пиши `SKILL.md` руками с нуля — есть `skill-forge`, он проведёт по всем шагам
(сначала ресёрч и evals, потом текст):

```bash
cd agents-workflow
python3 skills/skill-forge/scripts/skill_forge.py check "Go"        # а вдруг уже есть
python3 skills/skill-forge/scripts/skill_forge.py scaffold go-best-practices
# ... заполнить шаблон ...
python3 skills/skill-forge/scripts/skill_forge.py validate go-best-practices
python3 skills/skill-forge/scripts/skill_forge.py register go-best-practices --intent "Go implementation"
```

`validate` — не формальность, он ловит реальные вещи: нарушения спецификации
Agent Skills (длина описания, символы в имени, размер тела), битые ссылки,
незаполненные плейсхолдеры, отсутствие нужных секций и host-специфичные поля,
которые сломают скилл на другом агенте.

Секции проверяются по `metadata.kind` из шапки — `technology`, `discipline`,
`process` или `toolkit`. У процессного скилла никто не требует раздела
`## Testing`, у языкового — требует.

---

## Вендорные скиллы

Чужие наборы скиллов мы **не копируем** в репозиторий — подключаем git-сабмодулем
и раскладываем симлинками. Так апстрим остаётся апстримом, а diff не забивается
чужим кодом.

Сейчас подключён один:

- `vendor/hyperresearch` — тяжёлый 16-шаговый пайплайн ресёрча (ветка под `deep-research`)

### Поставить у себя

```bash
git submodule update --init --recursive
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py vendor link
```

`vendor link` создаёт `agents-workflow/skills/<имя>/` для каждого вендорного
скилла и дописывает их в `agents-workflow/.gitignore`, чтобы симлинки не уехали
в коммит. Дальше они ничем не отличаются от своих: так же ищутся, так же
роутятся, так же попадают в граф знаний.

### Обновить вендора

```bash
cd agents-workflow
python3 skills/skill-forge/scripts/skill_forge.py vendor unlink
cd vendor/hyperresearch && git checkout <новая-ревизия> && cd ../..
# обновить строку с коммитом в skills/VENDOR.md
python3 skills/skill-forge/scripts/skill_forge.py vendor link
cd .. && git add agents-workflow/vendor/hyperresearch agents-workflow/skills/VENDOR.md
```

Порядок важен: `unlink` до смены ревизии, `link` после. Иначе останутся
симлинки на скиллы, которых в новой ревизии уже нет.

### Добавить нового вендора

1. `git submodule add <url> agents-workflow/vendor/<имя>`
2. Добавить строку в таблицу в `skills/VENDOR.md`: путь, апстрим, коммит,
   родитель в дереве, корень скиллов внутри сабмодуля, layout (`dir` или `flat`).
3. `vendor link`.

Таблица в `VENDOR.md` — не документация ради документации, её парсят скрипты.
Забудешь строку — скиллы не подхватятся.

### Про hyperresearch отдельно

Разложенные файлы шагов — это **шаблоны** пакета, а не готовые скиллы: в девяти
из них остались плейсхолдеры вида `<< p.source_target >>`, которые апстримный
`hyperresearch install` подставляет при установке в свой vault. Процедуру по ним
читать можно, а числовые бюджеты — нет, их надо брать из выбранного профиля.
Для обычных проверок фактов бери встроенный `deep-research`, он дешевле.

---

## Перед коммитом

```bash
cd agents-workflow
python3 skills/skill-forge/scripts/skill_forge.py validate <изменённый-скилл>
python3 skills/knowledge-graph/scripts/graph_build.py     # граф пересобрался
python3 skills/skill-forge/scripts/skill_forge.py agents status
```

Если правил описание или имя скилла — прогони фикстуры из
`skills/evals/routing-smoke.md`: три триггера и один near-miss на скилл. Роутинг
зависит от модели, поэтому в записи результата всегда указывай хост и модель,
иначе это не результат.

Если в коммит попал PDF, проверь, что он является объектом LFS, а не блобом:

```bash
git lfs ls-files                       # новый PDF обязан быть в списке
git lfs fsck                           # объекты целые
```

Если это не так, то
`git rm --cached "<файл.pdf>"` и повторный `git add` после
`git lfs track "*.pdf"`. Флаг `-text` в `.gitattributes` обязателен: иначе git
попытается нормализовать переводы строк в бинарном файле.

Изменил поведение — обнови `specs/spec.md` тем же коммитом. Это правило, а не
пожелание: индекс, который отстаёт от содержимого, хуже, чем его отсутствие.

---

## Работа с агентом

Агент читает `AGENTS.md` (Claude Code — через `CLAUDE.md`) и дальше сам
подбирает скиллы по описаниям. От тебя нужен нормально поставленный запрос;
масштаб процесса он выберет сам — от «просто поправить опечатку» до «спека,
ветка, тесты, PR».

Что стоит знать:

- каждый твой запрос дословно ложится в `prompts/<дата>.md` — это архив, а не лог;
- для непустячной задачи агент заведёт сессию в `agent-memory/` и спеку в `specs/`;
- перед походом в интернет он обязан проверить `knowledge-base/`;
- решения, которые переживут задачу, уезжают в `.agents/context/` или в `adrs/`.

Если агент полез в `docs/` — останови его. Это единственная папка, где его
правки считаются ошибкой по определению.
