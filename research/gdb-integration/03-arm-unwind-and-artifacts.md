# ARM unwind и артефакты: минимальная доказуемая интеграция

Дата: 29.10.2026. Покрытие R-DEBUG-1: §§3–4,7,9–10,13; D01,D07,D12,D15,D17,D18. Это исследование и проект проверок; реализация compiler «луч» и отладка на STM32 не выполнялись. [Реестр ширины](../runs/luch-gdb-integration-b64a7f/temp/batch-arm.json), [версионное уточнение](../runs/luch-gdb-integration-b64a7f/temp/batch-arm-depth.json), [interim position](../notes/interim-arm-unwind-artifacts.md).

## Решение: debugger CFI без автоматического runtime unwind

Начальный профиль следует строить вокруг host `.debug_frame`, сгенерированной штатным LLVM ARM backend. Объектные debug metadata остаются на компьютере, а исполняемый образ сохраняет предусмотренный загрузчиком формат. Включать runtime unwind tables лишь потому, что нужен `bt`, оснований нет: такое решение может добавить ненужные symbols и изменить состав образа. Разделение поддерживается одновременно стандартом, current upstream implementation и локальным C-контролем; эти уровни подтверждают разные утверждения и не заменяют друг друга.

В [AADWARF32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst), release-quality редакции от 23.01.2026, обязанность выпускать `.debug_frame` сформулирована для producers of relocatable files, поддерживающих debugger unwind. Это сильнее вкусового предпочтения определённого имени секции. Тем не менее соблюдение выбранного Arm32 ABI нельзя вывести из target triple: раздел 9 спецификации должен проверять реальную CFI и поведение принятого GDB. Готовность P0 включает стек, а не одну таблицу строк.

## Какие данные восстанавливает стек

Чтобы показать caller, debugger должен восстановить предыдущие значения SP, PC/return address и необходимых регистров. [AAPCS32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst) задаёт сохраняемые регистры и выравнивание публичной границы. CFI должна объяснять фактический пролог, промежуточные изменения стека и точки возврата, а не изображать одну постоянную форму кадра. Поэтому сохранение frame pointer полезно, но само по себе не является критерием D07/D12.

Проектное следствие — хранить смысл переменной во frontend и оставить физический frame layout backend. [ARMFrameLowering](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp) подтверждает именно эту организацию: CFI размещается после определения реальных действий пролога. Вычислять смещения locals во frontend по предполагаемому `push` опасно: backend может выбрать другой набор spills или изменить SP. Для первых тестов нужны стабильные stack slots, но и они адресуются через действительные frame rules.

Caller values проверяют больше, чем список имён в `bt`. В тесте с цепочкой `main → worker → increment` остановка внутри `increment` должна позволять выбрать `worker`, прочитать его живой параметр и local, затем вернуться к текущему кадру. Случай, когда все значения выглядят верно лишь в innermost frame, не закрывает P1. Отдельные fixtures с рекурсией, несколькими return paths и non-leaf функцией должны исключить случайное совпадение предполагаемых offsets.

## EHABI и CANTUNWIND: опасная подмена

[EHABI32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst) описывает runtime unwinding и personality routines. Секция `.ARM.exidx` может содержать `EXIDX_CANTUNWIND`, поэтому один её факт наличия не доказывает полезной unwind recipe. Развёрнутые runtime tables могут создавать зависимость от personality; заглушка с подходящим именем не доказывает корректность этой зависимости.

В [ARMException.cpp точного LLVM23.1.0](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp) выбор debug CFI отделён от решения о EHABI entry/personality. Файл после отказа web-cache прочитан прямым HTTPS-запросом, raw content и SHA-256 сохранены в [журнале](../runs/luch-gdb-integration-b64a7f/temp/gap-arm-http-results.json). Это объясняет, почему в одном объекте могут одновременно присутствовать полноценная `.debug_frame` для host и CANTUNWIND в runtime index. Сообщение CANTUNWIND относится к конкретному механизму раскрутки; оно не запрещает debugger использовать другую достоверную информацию.

Нельзя переносить старую рекомендацию `-arm-disable-ehabi` или произвольную комбинацию `nounwind`/`uwtable` как универсальный современный рецепт. [Историческая дискуссия LLVM](https://lists.llvm.org/pipermail/llvm-dev/2014-February/070119.html) показывает, что эти границы менялись. Выбор флагов должен иметь связку «точная версия → сохранённая команда → исследованный объект → final ELF → проверка GDB», а не ссылку на старый форум.

## Что удалось проверить локально

[Контрольный эксперимент](../experiments/gdb/README.md) использовал имеющийся Clang22.1.7, C-исходник с тремя функциями, ARM Cortex-M4 Thumb target и O0. [JSON](../experiments/gdb/clang-arm-result.json) сохраняет argv, результаты и ограничения; [frames dump](../experiments/gdb/artifacts/full.frames.txt) доступен для повторного разбора. Устанавливать инструменты для этой проверки не потребовалось.

| Вариант C-контроля | Наблюдение |
|---|---|
| `-gdwarf-4 -gline-tables-only` | Три FDE и `.debug_frame`; variable/parameter/subprogram DIE отсутствуют |
| `-g -gdwarf-4` | Три FDE, семь variable DIE, два formal_parameter DIE, `_Bool` в один байт |
| Full плюс отключение runtime unwind tables | Host CFI сохраняется; undefined runtime symbols отсутствуют |
| Full плюс `-funwind-tables` | Добавляется undefined `__aeabi_unwind_cpp_pr0` |

Во всех шести конфигурациях контрольная `.text` имеет одинаковый SHA-256; `.debug_*` не имеют SHF_ALLOC. Это наблюдение про конкретный C-контроль, не гарантия byte identity всех debug/release программ. Изменение порядка debug flags в данном Clang меняло фактическую полноту metadata, поэтому проверять режим нужно по результату, а не по перечислению аргументов.

В FDE-контроле видны return-address column14, CFA через r13 и изменения после пролога, включая сохранение LR и r7. Но файлы являются relocatable objects: адресные диапазоны ещё не адреса загруженной firmware. Локальный [GDB17.2](../experiments/gdb/tool-capabilities-result.json) не поддерживает ARM; итоговый exit code одной пробы оказался нулевым несмотря на диагностический отказ `set architecture arm`. Следовательно, динамический unwind сейчас не проверен даже на этой контрольной программе.

## От объекта к final ELF и BIN

Linker разрешает relocations и выбирает окончательную карту. Проверять только `.o` недостаточно: final link может отбросить функции, изменить размещение, оставить неразрешённую runtime dependency либо ошибочно сделать debug data загружаемыми. Для каждой профильной сборки сохранить ELF, BIN и map, не перезаписывая исходный ELF при конверсии. [llvm-objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html) определяет binary output как образ памяти без symbol/relocation информации, поэтому символы остаются в парном ELF на host.

[LLD](https://lld.llvm.org/ELF/linker_script.html) отличает NOLOAD/SHT_NOBITS от отсутствия SHF_ALLOC; [GNU section types](https://sourceware.org/binutils/docs/ld/Output-Section-Type.html) отдельно отмечают поведение allocation в ELF. Предлагаемый критерий D18: все host debug sections не имеют SHF_ALLOC и не входят в PT_LOAD. Для резервирования heap/stack задача иная: отсутствие initializer bytes в BIN при сохранении требуемого runtime адресного пространства. Эти проверки не объединяются одним поиском строки `NOLOAD` в script.

[VMA и LMA](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html) различаются: байты initial data могут храниться во flash, а после startup находиться в RAM. Manifest поэтому содержит и загрузочные диапазоны, и профиль исполнения, и использованный linker-script hash. Проверка loader image не сравнивает изменившуюся RAM `.data` с исходными initializer bytes; она выбирает неизменяемые диапазоны, подходящие конкретной фазе выполнения.

## Thumb addresses и identity

[AAELF32 2025Q4](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst) задаёт установленный младший бит значения Thumb function symbol; адрес инструкции для byte-range сравнения имеет другую форму. Нормализация применяется к конкретному виду сравнения, а не слепо ко всем числам в metadata. При повторном чтении `main` этого стандарта обнаружена дата выпуска после даты исследования, поэтому приведена закреплённая редакция от января 2026 года.

Хеш ELF на диске связывает host artifact с manifest, но не доказывает содержимое target. После `load` и до установки software breakpoints нужно проверить неизменяемые executable/readonly ranges, насколько это позволяет устройство. Уже установленные software breakpoints могут менять байты кода, поэтому момент и способ readback фиксируются. Если проверка target недоступна, результат называется «identity unverified»; автоматическая перепрошивка при attach не служит допустимым доказательством прежнего образа.

## Минимальный эксперимент для закрытия пробелов

G0 должен сначала подтвердить ARM-capable GDB и принятые LLVM tools по фактическим возможностям. Затем повторить C-контроль на точной версии23.1, связать его с подходящими startup/linker script и сохранить final ELF. Проверить символы/атрибуты, исключить необоснованные undefined symbols и подтвердить ranges CFI относительно disassembly. Средства [readelf](https://sourceware.org/binutils/docs/binutils/readelf.html) и [llvm-readobj](https://llvm.org/docs/CommandGuide/llvm-readobj.html) помогают прочитать структуру, но не заменяют execution assertions.

Порядок acceptance: D01 — адрес/символ; D07 — три обычных кадра; D12 — caller values; D15 — действительное место параметра после пролога; D17 — прочитанные target bytes; D18 — профильный BIN и отсутствие загружаемой debug информации. Для каждого шага сохранять expected/actual, PC, tool versions и artifact hashes. Применить ту же матрицу к `.luch` после появления настоящего compiler. Отдельно проверить несколько return paths и рекурсию, не расширяя это доказательство на ISR/HardFault/RTOS.

Чтобы тест не засчитал случайное восстановление, использовать разные sentinel values в каждом кадре и после вызова менять caller scratch registers. Остановки по instruction PC разместить до сохранения LR, после него, после изменения SP и в поддерживаемых участках эпилога. Сохранять реальные unwind rules для каждой такой точки, а недоступные значения отличать от ошибочно прочитанных. Для исходных checkpoints проверять живые значения после завершённой инициализации. Если выбранный стековый профиль не показывает register-to-stack переход на пользовательской строке, это допустимое устройство теста, но не основание записать в отчёт поддержку всех register locations. Отдельный отрицательный пример с намеренно несовпадающим ELF должен отвергаться до чтения убедительно выглядящих переменных.

## Позиция и условия пересмотра

Рекомендация остаётся однозначной: штатная host CFI, парные ELF/BIN, final-link проверки и независимая target identity. Не добавлять runtime exception библиотеку ради одного GDB. Архитектурная уверенность высокая; конкретный рецепт LLVM23.1 и динамический P0/P1 пока открыты. Пересмотр нужен, если воспроизводимый final-ELF тест на принятом toolchain покажет иной обязательный CFI механизм либо реальную необходимость runtime component. Одна секция, нулевой exit code или непротестированный пример из tutorial такого пересмотра не обосновывают.
