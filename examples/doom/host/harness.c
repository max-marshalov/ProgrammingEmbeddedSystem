/*
 * Host harness for the Luch Doom engine. Luch IR uses fixed physical
 * addresses; mmap them at the same addresses here. The frame is the 1024-byte
 * SSD1306 page buffer at 0x10008000, matching the QEMU layout.
 */
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#define ASSET_ADDR 0x08040000u
#define CCM_ADDR   0x10000000u
#define CCM_SIZE   0x10000u
#define FRAME_ADDR 0x10008000u
#define FRAME_SIZE 1024u

extern uint32_t luch_run(void);

void __luch_runtime_error(int code) {
    fprintf(stderr, "luch runtime error %d\n", code);
    exit(100 + code);
}

static void die(const char *what) {
    fprintf(stderr, "%s: %s\n", what, strerror(errno));
    exit(2);
}

int main(int argc, char **argv) {
    if (argc != 3) {
        fprintf(stderr, "usage: %s <doom_assets.bin> <frame.bin>\n", argv[0]);
        return 2;
    }
    int fd = open(argv[1], O_RDONLY);
    if (fd < 0) die("open assets");
    struct stat st;
    if (fstat(fd, &st) != 0 || st.st_size <= 0) die("stat assets");
    void *assets = mmap((void *)(uintptr_t)ASSET_ADDR, (size_t)st.st_size,
                        PROT_READ, MAP_PRIVATE | MAP_FIXED, fd, 0);
    if (assets == MAP_FAILED) die("mmap assets");
    void *ccm = mmap((void *)(uintptr_t)CCM_ADDR, CCM_SIZE,
                     PROT_READ | PROT_WRITE,
                     MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED, -1, 0);
    if (ccm == MAP_FAILED) die("mmap ccm");
    memset(ccm, 0, CCM_SIZE);

    uint32_t result = luch_run();
    FILE *out = fopen(argv[2], "wb");
    if (!out) die("open frame");
    if (fwrite((void *)(uintptr_t)FRAME_ADDR, 1, FRAME_SIZE, out) != FRAME_SIZE) die("write frame");
    if (fclose(out) != 0) die("close frame");
    printf("host result=0x%08x\n", result);
    return result == 0x600d ? 0 : 1;
}
