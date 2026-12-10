# ProgrammingEmbeddedSystem

Компилятор языка «луч» (Luch) для микроконтроллеров STM32 и материалы стенда
SDK-1.1M. Он переводит исходники `.luch` в LLVM IR или прошивку для
32-битных ARM-микроконтроллеров; результат проверяется в QEMU и на реальной
плате.

Репозиторий ведут человек и ИИ-агент. Этот файл — руководство для человека.
Правила для агентов собраны в [AGENTS.md](AGENTS.md); `CLAUDE.md` — короткая
ссылка на `AGENTS.md` для Claude Code.

## Быстрый старт

```bash
git clone git@github.com:max-marshalov/ProgrammingEmbeddedSystem.git
cd ProgrammingEmbeddedSystem
git submodule update --init --recursive   # SDK_cLAB в docs/vendor/
git lfs install && git lfs pull           # PDF вместо LFS-указателей
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents link
```

Команда `agents link` создаёт локальные символические ссылки `.claude/skills`
и `.agents/skills`, через которые агенты находят навыки. Ссылки не попадают в
Git; на новой машине команду нужно повторить.

Проверка окружения:

```bash
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents status
git lfs ls-files | wc -l   # в репозитории 14 PDF
```

Сборка компилятора, запуск примеров и прошивка платы описаны в
[compiler/README.md](compiler/README.md). Для сборки и проверки прошивки нужны
JDK 17+, LLVM 23.1, Python 3 и QEMU; точные версии и переменные окружения — в
том же файле.

## Что где лежит

| Путь | Назначение |
|---|---|
| `compiler/` | компилятор Luch, примеры, тесты, сборка дистрибутива |
| `examples/` | прикладные программы на Luch: [тетрис](examples/tetris/README.md), [порт Doom](examples/doom/README.md), [ОСРВ для STM32F4](examples/luch-rtos/README.md) |
| `docs/` | исходные материалы: требования, спецификации языка и библиотеки, описание железа и инструментов. **Пишет только человек** |
| `docs/vendor/` | PDF-первоисточники (Git LFS) и сторонний SDK_cLAB (подмодуль, GPL-3.0) |
| `experiments/` | автономные проверки на стенде: [clab-probe](experiments/clab-probe/README.md), [sdk11m-probe](experiments/sdk11m-probe/README.md) |
| `agents-workflow/` | навыки и контракт агента; точка входа — [AGENTS.md](AGENTS.md) |
| `specs/`, `adrs/`, `tasks/`, `TASKS.md` | спецификации, архитектурные решения и реестр задач; ведёт агент |
| `research/`, `knowledge-base/`, `agent-memory/` | исследования, проверенные факты и состояние сессий; ведёт агент |
| `prompts/` | исторический архив запросов; автоматически не пополняется |

## Правила

- `docs/` — зона человека. Агент читает и цитирует эти файлы, но не правит,
  не переформатирует и не удаляет их. Замеченную ошибку он описывает в ответе
  или в `specs/`.
- Сгенерированные каталоги (`specs/`, `adrs/`, `agent-memory/`, `research/`,
  `knowledge-base/`, `tasks/`) не создавайте и не правьте вручную: их ведёт
  агент, иначе индексы разойдутся с содержимым.
- `prompts/` — исторический архив; не пополняйте его без явной просьбы.
- PDF в `docs/vendor/` хранятся в Git LFS. Новый PDF должен попасть в
  `git lfs ls-files`; целостность проверяется командой `git lfs fsck`.
- Изменение поведения компилятора или среды выполнения сопровождается
  записью в changelog изменённой спецификации в том же коммите.
- Перед правкой навыка прочитайте
  [agents-workflow/skills/AUTHORING.md](agents-workflow/skills/AUTHORING.md) и
  [agents-workflow/skills/VENDOR.md](agents-workflow/skills/VENDOR.md); проверки
  описаны в [AGENTS.md](AGENTS.md).

## Документация

- Основные документы: [requirements.md](docs/requirements.md),
  [language_spec.md](docs/language_spec.md),
  [stdlib_spec.md](docs/stdlib_spec.md), [hardware.md](docs/hardware.md),
  [toolchain.md](docs/toolchain.md).
- [compiler/README.md](compiler/README.md) — сборка, запуск и прошивка.
- [Luch Debug для VS Code](vscode-luch-debug/README.md) — установка VSIX, запуск в QEMU по F5 и Live Expressions.
- [Отладка SDK-1.1M из VS Code](vscode-luch-debug/SDK1.md) — сборка, первая прошивка и подключение к STM32F427 через встроенный FT2232.
- [F4 Discovery Debug Lab](examples/f4discovery-debug-lab/README.md) — отдельная прошивка для проверки панелей отладчика, включая SWO, RTT, RTOS и HardFault.
- Каталоги: [specs/spec.md](specs/spec.md), [adrs/README.md](adrs/README.md),
  [TASKS.md](TASKS.md), [docs/vendor/README.md](docs/vendor/README.md).
  `INDEX.md` генерируются локально и не коммитятся.
- [agents-workflow/skills/ROUTER.md](agents-workflow/skills/ROUTER.md) — каталог
  навыков.

## Работа с агентом

Агент читает [AGENTS.md](AGENTS.md) (Claude Code — через `CLAUDE.md`) и сам
выбирает навыки по их описаниям. Для нетривиальной задачи агент создаёт сессию
в `agent-memory/` и спецификацию в `specs/`. `prompts/` — исторический архив,
новые сообщения туда автоматически не пишутся. Если агент пытается изменить файл
в `docs/`, остановите его и укажите на это правило.
