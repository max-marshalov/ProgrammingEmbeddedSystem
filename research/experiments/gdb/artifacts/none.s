	.syntax	unified
	.eabi_attribute	67, "2.09"	@ Tag_conformance
	.cpu	cortex-m4
	.eabi_attribute	6, 13	@ Tag_CPU_arch
	.eabi_attribute	7, 77	@ Tag_CPU_arch_profile
	.eabi_attribute	8, 0	@ Tag_ARM_ISA_use
	.eabi_attribute	9, 2	@ Tag_THUMB_ISA_use
	.fpu	fpv4-sp-d16
	.eabi_attribute	27, 1	@ Tag_ABI_HardFP_use
	.eabi_attribute	36, 1	@ Tag_FP_HP_extension
	.eabi_attribute	34, 1	@ Tag_CPU_unaligned_access
	.eabi_attribute	17, 1	@ Tag_ABI_PCS_GOT_use
	.eabi_attribute	20, 1	@ Tag_ABI_FP_denormal
	.eabi_attribute	21, 0	@ Tag_ABI_FP_exceptions
	.eabi_attribute	23, 3	@ Tag_ABI_FP_number_model
	.eabi_attribute	24, 1	@ Tag_ABI_align_needed
	.eabi_attribute	25, 1	@ Tag_ABI_align_preserved
	.eabi_attribute	38, 1	@ Tag_ABI_FP_16bit_format
	.eabi_attribute	18, 4	@ Tag_ABI_PCS_wchar_t
	.eabi_attribute	26, 2	@ Tag_ABI_enum_size
	.eabi_attribute	14, 0	@ Tag_ABI_PCS_R9_use
	.file	"control.c"
	.text
	.globl	increment                       @ -- Begin function increment
	.p2align	2
	.type	increment,%function
	.code	16
	.thumb_func
increment:                              @ @increment
	.fnstart
@ %bb.0:
	.pad	#8
	sub	sp, #8
	str	r0, [sp, #4]
	ldr	r0, [sp, #4]
	adds	r0, #1
	str	r0, [sp]
	ldr	r0, [sp]
	add	sp, #8
	bx	lr
.Lfunc_end0:
	.size	increment, .Lfunc_end0-increment
	.cantunwind
	.fnend
                                        @ -- End function
	.globl	worker                          @ -- Begin function worker
	.p2align	2
	.type	worker,%function
	.code	16
	.thumb_func
worker:                                 @ @worker
	.fnstart
@ %bb.0:
	.save	{r7, lr}
	push	{r7, lr}
	.pad	#16
	sub	sp, #16
	str	r0, [sp, #12]
	ldr	r0, [sp, #12]
	bl	increment
	str	r0, [sp, #8]
	ldr	r0, [sp, #8]
	adds	r0, #5
	str	r0, [sp, #4]
	ldr	r0, [sp, #4]
	add	sp, #16
	pop	{r7, pc}
.Lfunc_end1:
	.size	worker, .Lfunc_end1-worker
	.cantunwind
	.fnend
                                        @ -- End function
	.globl	entry                           @ -- Begin function entry
	.p2align	2
	.type	entry,%function
	.code	16
	.thumb_func
entry:                                  @ @entry
	.fnstart
@ %bb.0:
	.save	{r7, lr}
	push	{r7, lr}
	.pad	#8
	sub	sp, #8
	movs	r0, #10
	str	r0, [sp, #4]
	ldr	r0, [sp, #4]
	bl	worker
	str	r0, [sp]
	ldr	r0, [sp]
	movw	r1, :lower16:RESULT
	movt	r1, :upper16:RESULT
	str	r0, [r1]
	ldr	r0, [sp]
	subs	r0, #16
	clz	r0, r0
	lsrs	r0, r0, #5
	movw	r1, :lower16:FLAG
	movt	r1, :upper16:FLAG
	strb	r0, [r1]
	add	sp, #8
	pop	{r7, pc}
.Lfunc_end2:
	.size	entry, .Lfunc_end2-entry
	.cantunwind
	.fnend
                                        @ -- End function
	.type	RESULT,%object                  @ @RESULT
	.bss
	.globl	RESULT
	.p2align	2, 0x0
RESULT:
	.long	0                               @ 0x0
	.size	RESULT, 4

	.type	FLAG,%object                    @ @FLAG
	.globl	FLAG
FLAG:
	.byte	0                               @ 0x0
	.size	FLAG, 1

	.ident	"clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)"
	.section	".note.GNU-stack","",%progbits
	.addrsig
	.addrsig_sym increment
	.addrsig_sym worker
	.addrsig_sym RESULT
	.addrsig_sym FLAG
	.eabi_attribute	30, 6	@ Tag_ABI_optimization_goals
