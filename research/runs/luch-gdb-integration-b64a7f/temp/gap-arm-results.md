# Gap fetch: LLVM23 и dated Arm ABI

Шаг8, CG-01/CG-05. [Manifest](batch-gap-arm.json), [HTTP provenance](gap-arm-http-results.json). Прочитано6 новых точных source pages, cap6 не превышен; дополнительные широкие поиски не выполнялись.

## CG-01 — частично закрыт: версия источников подтверждена, execution остаётся открытым

Web-cache отказал для точного llvmorg-23.1.0. Прямой HTTPS GET официальных raw URLs успешно прочитал:

- [ARMException.cpp](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp): Debug CFI path отдельно от CantUnwind/personality.
- [llvm-c/DebugInfo.h](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h): Declare/DbgValue record insertion API, new-format precondition, AutoVariable/ParameterVariable. AtEnd вставляет record до terminator при его наличии.
- [SourceLevelDebugging.md](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md): четырёхоперандные declare/value records, address/value distinction, records default и запрет смешивания с legacy intrinsics.

Текстовый контракт и минимальная API-поверхность теперь подтверждены целевой версией, а не только current doxygen. Ошибочный.rst путь проверен реальным HTTP404; corrected.md даётHTTP200. Parser tests не были прочитаны; native parser/verifier этой версии не запускался. Наличие функций в header не доказывает экспонирование в будущей Kotlin binding. Указание release short commit не расширялось в вымышленный fullSHA. Поэтому безусловный статус «работает на LLVM23» всё ещё недопустим.

Source notes: hpr-gap-arm-04…06. Raw files сохранены под temp/llvm23-*.source.txt с SHA-256 в журнале. Изменён только источник ARMException в досье03; root spec не редактировалась.

## CG-05 — закрыт документально, final CFI остаётся проверкой

Прочитаны [AADWARF32](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst), [AAPCS32](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst), [EHABI32](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst) тега2025Q4. Все три объявляют issue23January2026 и Release quality.

- AADWARF32 содержит обязанность .debug_frame в разделе obligations on producers of relocatable files для debugger unwinding, caller-SP CFA и CIE rules. Документ — Arm ABI integration, не обещание любой произвольной ARM binary/debugger.
- AAPCS32 сохраняет SP alignment и register preservation, но допускает platform-specific frame-chain policy. Простой frame pointer не заменяет D07/D12.
- EHABI32 сохраняет CANTUNWIND и personality dependency; leaf/prologue ограничения runtime exception model не объявляются полноценным asynchronous debugger unwind.

Нормативные ссылки досье03 закреплены на этих прочитанных редакциях. Source notes: hpr-gap-arm-01…03. Actual LLVM23 final ELF, полная CFI по PC и caller values по-прежнему проверяются D07/D12/D15, не закрываются чтением стандарта.

## Что эта волна не решала

Ни один общий стандарт не выбирает смысл shadowing initializer в «луче» и не создаёт отсутствующий compiler. CG-02/CG-06 остаются семантическими/эмпирическими границами, а не поводом расширять источникосбор без результата.
