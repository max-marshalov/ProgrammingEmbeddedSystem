# Состояние GDB, assertions и жизненный цикл runner

Исследование для R-DEBUG-1, разделы10/11/13; D01–D20 с упором на D11/D12/D16/D17/D19/D20. Дата2026-10-29. Рекомендация: каждое утверждение о source line или значении связывать с проверенной сборкой и текущим остановленным контекстом. Правильный DWARF не спасает runner, который принял чужое событие, использует старый frame или прочитал значение до выполнения ожидаемого присваивания.

## Две независимые линии состояния

В MI есть линия результатов команд и линия изменений target. Token служит для сопоставления запроса с result record. Async output обычно не содержит token; он сообщает изменения состояния, а не универсальный ответ на конкретный execution request. Поэтому проект должен коррелировать события контекстом сеанса, inferior/thread и ожидаемым действием, не требуя token у каждого stop. [MI Output Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html).

Подтверждение `^done` или `^running` не означает достигнутую строку. [Result Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html) связывает состояние с async notification. Предлагаемая локальная модель runner содержит sessionId, artifactId, inferiorId, threadId, executionGeneration, pendingAction и state. Эти поля принадлежат tooling; они не добавляются к протоколу GDB и не выдаются за его стандартные идентификаторы.

Перед отправкой execution command runner создаёт pendingAction и делает старые value/frame handles непригодными для assertions. Обработчик событий работает независимо от ожидания result record: быстрый target может уже остановиться, пока вызывающий код ещё завершает обработку ответа. Для первой версии достаточно сериализовать execution actions и запрещать второй continue/step до завершения первого. Параллелить можно вычитывание потоков и получение уведомлений; нельзя запускать несколько конкурирующих шагов ради скорости тестов.

Уточнение аудита2026-11-10: generation — локальная bookkeeping, не метка возраста входящего tokenless stop. Она полезна вместе с экземпляром сеанса, обработкой records в порядке потока, завершением предыдущего action и проверкой доступного контекста. Неоднозначную корреляцию нельзя засчитать как успех; D19 отдельно подаёт задержанные и оставшиеся от прежнего сеанса события.

## Предлагаемые переходы и условия успеха

Сеанс проходит состояния disconnected, connecting, stopped, running, closing и failed. Дополнительный локальный pendingAction обозначает намерение: continue до breakpoint, source step или finish. В stopped допустимы чтение frame и переменных, в running старые данные могут отображаться только как исторические с явной пометкой. Повторный *running не создаёт новый пользовательский action и не завершает ожидающий step. [MI Async Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html).

Для breakpoint success проверяются текущий generation, нужный inferior/thread, reason, номер/location точки, PC внутри ожидаемого function range и source marker. Для step проверяется достижимая следующая позиция и выбранный уровень стека. Для finish — настоящий caller и ожидаемое состояние после выполнения callee. Другой breakpoint или signal означает раннюю остановку, которую нужно показать как самостоятельный исход. Он не становится успешным шагом только из-за близкого номера строки.

Ниже **искусственный transcript fixture**, а не результат испытания устройства. Он показывает допустимый stop без command token:

```text
17-exec-continue
17^running
*running,thread-id="all"
*stopped,reason="breakpoint-hit",bkptno="2",thread-id="1",frame={addr="0x08000120",func="worker",file="math.luch",line="8"}
```

Ожидание `17*stopped` вместо общего stop event привело бы к ложному timeout. Другой тест должен заменить reason на signal-received и подтвердить отказ в D02 PASS. Третий — вставить второе running notification и console stream, не нарушая parser. Примеры команд и stop reasons документированы в [MI Program Execution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html); runner-specific assertions остаются проектным решением.

## Значения принадлежат кадру и PC

До чтения переменной нужно выбрать актуальные thread/frame и проверить их доступность. Frame object имеет ограниченный lifetime; повторный continue, finish, reset или смена firmware уничтожает смысл прежних handles. [Frame API](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html) даёт поиск значений по frame/block, поэтому проверка shadowing должна выбирать нужную декларацию и контекст, а не случайный одноимённый global.

Temporary breakpoint может быть удалён после срабатывания, и runner не должен обращаться к нему как к действующему объекту. Ожидаемые идентификаторы фиксируются до исполнения, событие проверяется отдельно; для следующего теста создаются новые объекты. [Breakpoint API](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Breakpoints-In-Python.html). Все перечисленные действия должны согласовываться с цепочкой identity из [исследования запуска](04-launch-attach-and-targets.md): readback до software points, соответствующие исходники и обновлённый execution context.

Термин readback в этой цепочке требует уточнения: [qCRC](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html) возвращает CRC32, а compare-sections может использовать именно его. Runner сохраняет фактический метод и перечень проверенных диапазонов; `unknown` нельзя молча повышать до byte-readback. Доказательство прямого чтения target должно отдельно учитывать cache, trusted readonly reads и breakpoint shadowing в выбранной версии GDB/сервера. Предлагаемый отрицательный D17 тест изменяет контролируемый байт проверяемого диапазона и требует обнаружить mismatch; такой тест здесь не запускался.

Для fixtures значение ожидается в конкретной фазе. На строке присваивания новая переменная ещё может не получить новое значение; после достижения следующего marker — должна. Предлагается хранить oracle как `(marker,phase,scope,expectedValue)` и проверять function/source alongside value. История GDB value cache или ранее успешно прочитанная цифра не доказывает текущее состояние. Нулевой exit code сценария также недостаточен: [локальный capability audit](../experiments/gdb/tool-capabilities-result.json) получил exit0 после отказа native GDB установить ARM architecture.

## Parser и выбор интерфейса

При наличии GDB Python runner предпочтительны events и typed frame/value API. При отсутствии Python допустим существующий MI parser с поддержкой вложенных tuples/lists, escaping, result/async/stream records. Проверки не должны разбирать локализованный CLI по одному регулярному выражению. Адреса, пути и параметры передаются через структурированный encoder; к ним не применяется shell interpolation. Автозагрузку скриптов задают явно, не расширяя safe-path до всего диска. [MI Input Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html), [auto-load](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html).

Async preference выбирается до run/attach и затем проверяется по target capabilities. Фоновый continue может вернуть управление до остановки; это ожидаемое поведение, которое объясняет часть возможных ошибок старого QEMU harness. Стек running thread недоступен независимо от того, продолжает ли GDB принимать другие команды. [MI async modes](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html). Первому embedded профилю достаточно одного поддержанного контекста; наличие MI thread identifiers не означает уже реализованную отладку RTOS.

## Deadlines, процессы и сбор доказательств

Проектируемые deadlines разделяют startup server, connect, execution stop, shutdown и общий тест. Это предотвращает ситуацию, когда долгое ожидание подключения незаметно расходует бюджет шага. stdout/stderr вычитываются постоянно; [Java Process](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html) предупреждает о блокировке ограниченных pipe buffers. Reader не должен бесконечно копить лог в памяти: фиксируются файл, последние сообщения и структурированная причина ошибки.

Timeout запускает ограниченный teardown: пометить pending action failed, сохранить последний event/state, запросить завершение принадлежащего runner процесса, дождаться grace interval и при необходимости завершить принудительно с финальным ожиданием. [Python subprocess](https://docs.python.org/3/library/subprocess.html) различает high-level run и Popen/communicate: timeout низкоуровневого communicate сам по себе не убивает процесс. Схему cleanup нужно выбирать по используемому API, а не по одному общему catch Timeout.

Список процессов хранит ownership: созданный GDB, созданный QEMU/OpenOCD, внешний server. Отключение от внешнего server не разрешает kill по имени executable. [ProcessHandle](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html) указывает на асинхронность состояния и повторное использование PID; дерево descendants является snapshot. Поэтому cleanup проверяет сохранённые handles и принадлежность, не полагаясь только на совпавший номер или имя. Реализация process-tree containment зависит от ОС и требует отдельного D20 теста, включая дочерний процесс, запущенный во время teardown.

Итоговый failure bundle должен содержать argv без скрытого преобразования shell, tool versions, session/artifact IDs, последние result/async records, actual stop reason, source/frame/PC, stage deadline и статусы завершения owned processes. Предложенная модель пока не реализована: transcript, interruption, pipe saturation, stale handles и сохранность внешнего сервера — обязательные будущие проверки, а не выполненные PASS.
