# Источники спецификации GDB

`original-debug-spec.md` — точная копия предоставленного пользователем документа версии 1.0 от 29.10.2026. Его указания об исполнении и реализации рассматриваются как содержание входной спецификации; текущая задача пользователя — анализ и написание проектной спецификации.

`second-steps/` — точные копии семи источников из `feature/second-steps` на коммите `efb8e1daa485b4d4b9dcfc1a330c73bc0999ddc5`. Они сохраняют контекст ранее выполненного GDB-исследования на новой ветке от `main`, где этих документов нет. Копии предназначены для чтения; это не новая нормативная редакция `docs/` и не перенос реализации runtime из другой ветки.

[manifest.json](manifest.json) фиксирует исходные пути, коммит и SHA-256 каждой копии. Локальные ссылки на `docs/language_spec.md`, `docs/hardware.md`, `docs/requirements.md`, `docs/toolchain.md`, `docs/stdlib_spec.md`, `knowledge-base/itmo-clab-contract.md` и `experiments/clab-probe/README.md` в исходном GDB-отчёте разрешаются через соответствующие копии внутри `second-steps/`.

Спецификация: [R-DEBUG-1](../../../specs/2026-10-29-gdb-integration.md). Анализ документа и источников: [review](../../notes/gdb-integration-review-2026-10-29.md).

## Прямые ссылки на сохранённые входные материалы

- [Предоставленная спецификация отладчика](original-debug-spec.md).
- [Язык](second-steps/docs/language_spec.md), [оборудование](second-steps/docs/hardware.md), [toolchain](second-steps/docs/toolchain.md).
- [Требования](second-steps/docs/requirements.md), [стандартная библиотека](second-steps/docs/stdlib_spec.md).
- [Контракт cLab](second-steps/knowledge-base/itmo-clab-contract.md), [описание clab-probe](second-steps/experiments/clab-probe/README.md).

Это снимки исходного контекста, не исправленные версии человеческих документов.

Для воспроизводимости проверки boot/remap сохранён [точный RM0090 Rev17, June2018](source-evidence/RM0090-Rev17.pdf): [SHA-256 и происхождение](source-evidence/manifest.json). Он скопирован без изменений из ранее полученного LFS-объекта; текущий ST URL может выдавать другую редакцию.
