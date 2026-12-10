# Design decisions

Separate VSIX shares the luch language id with the editor extension on its
own branch. The user selected Kotlin/JVM for the entire DAP adapter. The existing CLI
starts QEMU with a second, adapter-owned loopback monitor for RAM inspection.
Physical running reads require independent measurement before enablement.
