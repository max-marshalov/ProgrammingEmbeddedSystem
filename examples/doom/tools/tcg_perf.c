/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Deterministic dynamic instruction and memory counters for QEMU TCG. */
#include <glib.h>
#include <inttypes.h>
#include <stdio.h>
#include <string.h>

#include <qemu-plugin.h>

QEMU_PLUGIN_EXPORT int qemu_plugin_version = QEMU_PLUGIN_VERSION;

typedef struct {
    uint64_t executions;
    uint64_t instructions;
} BlockCounts;

typedef struct {
    uint64_t pc;
    struct qemu_plugin_scoreboard *scoreboard;
    qemu_plugin_u64 executions;
    qemu_plugin_u64 instructions;
    uint64_t total_executions;
    uint64_t total_instructions;
} Block;

typedef struct {
    uint64_t loads;
    uint64_t stores;
} MemoryCounts;

static GArray *blocks;
static GMutex blocks_lock;
static struct qemu_plugin_scoreboard *memory_scoreboard;
static qemu_plugin_u64 load_count;
static qemu_plugin_u64 store_count;
static char *output_path;

static gint compare_blocks(gconstpointer left, gconstpointer right)
{
    const Block *a = left;
    const Block *b = right;
    if (a->total_instructions != b->total_instructions) {
        return a->total_instructions > b->total_instructions ? -1 : 1;
    }
    if (a->pc != b->pc) {
        return a->pc < b->pc ? -1 : 1;
    }
    return 0;
}

static void on_translate(struct qemu_plugin_tb *tb, void *userdata)
{
    (void)userdata;
    Block block = {0};
    size_t count = qemu_plugin_tb_n_insns(tb);

    block.pc = qemu_plugin_tb_vaddr(tb);
    block.scoreboard = qemu_plugin_scoreboard_new(sizeof(BlockCounts));
    block.executions = qemu_plugin_scoreboard_u64_in_struct(
        block.scoreboard, BlockCounts, executions);
    block.instructions = qemu_plugin_scoreboard_u64_in_struct(
        block.scoreboard, BlockCounts, instructions);

    g_mutex_lock(&blocks_lock);
    g_array_append_val(blocks, block);
    g_mutex_unlock(&blocks_lock);

    qemu_plugin_register_vcpu_tb_exec_inline_per_vcpu(
        tb, QEMU_PLUGIN_INLINE_ADD_U64, block.executions, 1);
    for (size_t i = 0; i < count; i++) {
        struct qemu_plugin_insn *insn = qemu_plugin_tb_get_insn(tb, i);
        qemu_plugin_register_vcpu_insn_exec_inline_per_vcpu(
            insn, QEMU_PLUGIN_INLINE_ADD_U64, block.instructions, 1);
        qemu_plugin_register_vcpu_mem_inline_per_vcpu(
            insn, QEMU_PLUGIN_MEM_R, QEMU_PLUGIN_INLINE_ADD_U64, load_count, 1);
        qemu_plugin_register_vcpu_mem_inline_per_vcpu(
            insn, QEMU_PLUGIN_MEM_W, QEMU_PLUGIN_INLINE_ADD_U64, store_count, 1);
    }
}

static void on_exit(void *userdata)
{
    (void)userdata;
    uint64_t instructions = 0;
    uint64_t executions = 0;
    /* Translation events may repeat a PC after self-modifying code. */
    uint64_t translated = blocks->len;
    uint64_t loads = qemu_plugin_u64_sum(load_count);
    uint64_t stores = qemu_plugin_u64_sum(store_count);

    for (guint i = 0; i < blocks->len; i++) {
        Block *block = &g_array_index(blocks, Block, i);
        block->total_executions = qemu_plugin_u64_sum(block->executions);
        block->total_instructions = qemu_plugin_u64_sum(block->instructions);
        instructions += block->total_instructions;
        executions += block->total_executions;
        qemu_plugin_scoreboard_free(block->scoreboard);
    }
    g_array_sort(blocks, compare_blocks);

    FILE *out = fopen(output_path, "w");
    if (out == NULL) {
        qemu_plugin_outs("tcg_perf: cannot open output file\n");
        return;
    }
    fprintf(out,
            "{\"schema\":\"tcg-perf-v1\",\"instructions\":%" PRIu64
            ",\"blocks\":%" PRIu64 ",\"translated_blocks\":%" PRIu64
            ",\"loads\":%" PRIu64 ",\"stores\":%" PRIu64 ",\"hot_blocks\":[",
            instructions, executions, translated, loads, stores);
    guint hot = MIN((guint)32, blocks->len);
    for (guint i = 0; i < hot; i++) {
        const Block *block = &g_array_index(blocks, Block, i);
        fprintf(out,
                "%s{\"pc\":\"0x%" PRIx64 "\",\"instructions\":%" PRIu64
                ",\"executions\":%" PRIu64 "}",
                i == 0 ? "" : ",", block->pc, block->total_instructions,
                block->total_executions);
    }
    fprintf(out, "]}\n");
    if (fclose(out) != 0) {
        qemu_plugin_outs("tcg_perf: failed to close output file\n");
    }
}

QEMU_PLUGIN_EXPORT int qemu_plugin_install(qemu_plugin_id_t id,
                                           const qemu_info_t *info,
                                           int argc, char **argv)
{
    if (!info->system_emulation) {
        return -1;
    }
    for (int i = 0; i < argc; i++) {
        if (g_str_has_prefix(argv[i], "output=")) {
            g_free(output_path);
            output_path = g_strdup(argv[i] + strlen("output="));
        } else {
            return -1;
        }
    }
    if (output_path == NULL || output_path[0] == '\0') {
        return -1;
    }

    g_mutex_init(&blocks_lock);
    blocks = g_array_new(FALSE, FALSE, sizeof(Block));
    memory_scoreboard = qemu_plugin_scoreboard_new(sizeof(MemoryCounts));
    load_count = qemu_plugin_scoreboard_u64_in_struct(
        memory_scoreboard, MemoryCounts, loads);
    store_count = qemu_plugin_scoreboard_u64_in_struct(
        memory_scoreboard, MemoryCounts, stores);
    qemu_plugin_register_vcpu_tb_trans_cb(id, on_translate, NULL);
    qemu_plugin_register_atexit_cb(id, on_exit, NULL);
    return 0;
}
