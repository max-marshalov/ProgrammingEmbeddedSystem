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
	.file	1 "C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb" "control.c"
	.text
	.globl	increment                       @ -- Begin function increment
	.p2align	2
	.type	increment,%function
	.code	16
	.thumb_func
increment:                              @ @increment
.Lfunc_begin0:
	.loc	1 5 0                           @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:5:0
	.fnstart
	.cfi_sections .debug_frame
	.cfi_startproc
@ %bb.0:
	.pad	#8
	sub	sp, #8
	.cfi_def_cfa_offset 8
	str	r0, [sp, #4]
.Ltmp0:
	.loc	1 6 18 prologue_end             @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:6:18
	ldr	r0, [sp, #4]
	.loc	1 6 20 is_stmt 0                @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:6:20
	adds	r0, #1
	.loc	1 6 9                           @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:6:9
	str	r0, [sp]
	.loc	1 7 12 is_stmt 1                @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:7:12
	ldr	r0, [sp]
	.loc	1 7 5 epilogue_begin is_stmt 0  @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:7:5
	add	sp, #8
	bx	lr
.Ltmp1:
.Lfunc_end0:
	.size	increment, .Lfunc_end0-increment
	.cfi_endproc
	.cantunwind
	.fnend
                                        @ -- End function
	.globl	worker                          @ -- Begin function worker
	.p2align	2
	.type	worker,%function
	.code	16
	.thumb_func
worker:                                 @ @worker
.Lfunc_begin1:
	.loc	1 10 0 is_stmt 1                @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:10:0
	.fnstart
	.cfi_startproc
@ %bb.0:
	.save	{r7, lr}
	push	{r7, lr}
	.cfi_def_cfa_offset 8
	.cfi_offset lr, -4
	.cfi_offset r7, -8
	.pad	#16
	sub	sp, #16
	.cfi_def_cfa_offset 24
	str	r0, [sp, #12]
.Ltmp2:
	.loc	1 11 28 prologue_end            @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:11:28
	ldr	r0, [sp, #12]
	.loc	1 11 18 is_stmt 0               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:11:18
	bl	increment
	.loc	1 11 9                          @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:11:9
	str	r0, [sp, #8]
	.loc	1 12 17 is_stmt 1               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:12:17
	ldr	r0, [sp, #8]
	.loc	1 12 24 is_stmt 0               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:12:24
	adds	r0, #5
	.loc	1 12 9                          @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:12:9
	str	r0, [sp, #4]
	.loc	1 13 12 is_stmt 1               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:13:12
	ldr	r0, [sp, #4]
	.loc	1 13 5 epilogue_begin is_stmt 0 @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:13:5
	add	sp, #16
	pop	{r7, pc}
.Ltmp3:
.Lfunc_end1:
	.size	worker, .Lfunc_end1-worker
	.cfi_endproc
	.cantunwind
	.fnend
                                        @ -- End function
	.globl	entry                           @ -- Begin function entry
	.p2align	2
	.type	entry,%function
	.code	16
	.thumb_func
entry:                                  @ @entry
.Lfunc_begin2:
	.loc	1 16 0 is_stmt 1                @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:16:0
	.fnstart
	.cfi_startproc
@ %bb.0:
	.save	{r7, lr}
	push	{r7, lr}
	.cfi_def_cfa_offset 8
	.cfi_offset lr, -4
	.cfi_offset r7, -8
	.pad	#8
	sub	sp, #8
	.cfi_def_cfa_offset 16
	movs	r0, #10
.Ltmp4:
	.loc	1 17 9 prologue_end             @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:17:9
	str	r0, [sp, #4]
	.loc	1 18 25                         @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:18:25
	ldr	r0, [sp, #4]
	.loc	1 18 18 is_stmt 0               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:18:18
	bl	worker
	.loc	1 18 9                          @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:18:9
	str	r0, [sp]
	.loc	1 19 14 is_stmt 1               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:19:14
	ldr	r0, [sp]
	.loc	1 19 12 is_stmt 0               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:19:12
	movw	r1, :lower16:RESULT
	movt	r1, :upper16:RESULT
	str	r0, [r1]
	.loc	1 20 12 is_stmt 1               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:20:12
	ldr	r0, [sp]
	.loc	1 20 19 is_stmt 0               @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:20:19
	subs	r0, #16
	clz	r0, r0
	lsrs	r0, r0, #5
	.loc	1 20 10                         @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:20:10
	movw	r1, :lower16:FLAG
	movt	r1, :upper16:FLAG
	strb	r0, [r1]
	.loc	1 21 1 epilogue_begin is_stmt 1 @ C:\Users\User\Documents\Projects\ProgrammingEmbeddedSystem\ProgrammingEmbeddedSystem\research\experiments\gdb\control.c:21:1
	add	sp, #8
	pop	{r7, pc}
.Ltmp5:
.Lfunc_end2:
	.size	entry, .Lfunc_end2-entry
	.cfi_endproc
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

	.section	.debug_abbrev,"",%progbits
	.byte	1                               @ Abbreviation Code
	.byte	17                              @ DW_TAG_compile_unit
	.byte	1                               @ DW_CHILDREN_yes
	.byte	37                              @ DW_AT_producer
	.byte	14                              @ DW_FORM_strp
	.byte	19                              @ DW_AT_language
	.byte	5                               @ DW_FORM_data2
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	16                              @ DW_AT_stmt_list
	.byte	23                              @ DW_FORM_sec_offset
	.byte	27                              @ DW_AT_comp_dir
	.byte	14                              @ DW_FORM_strp
	.byte	17                              @ DW_AT_low_pc
	.byte	1                               @ DW_FORM_addr
	.byte	18                              @ DW_AT_high_pc
	.byte	6                               @ DW_FORM_data4
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	2                               @ Abbreviation Code
	.byte	52                              @ DW_TAG_variable
	.byte	0                               @ DW_CHILDREN_no
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	73                              @ DW_AT_type
	.byte	19                              @ DW_FORM_ref4
	.byte	63                              @ DW_AT_external
	.byte	25                              @ DW_FORM_flag_present
	.byte	58                              @ DW_AT_decl_file
	.byte	11                              @ DW_FORM_data1
	.byte	59                              @ DW_AT_decl_line
	.byte	11                              @ DW_FORM_data1
	.byte	2                               @ DW_AT_location
	.byte	24                              @ DW_FORM_exprloc
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	3                               @ Abbreviation Code
	.byte	53                              @ DW_TAG_volatile_type
	.byte	0                               @ DW_CHILDREN_no
	.byte	73                              @ DW_AT_type
	.byte	19                              @ DW_FORM_ref4
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	4                               @ Abbreviation Code
	.byte	36                              @ DW_TAG_base_type
	.byte	0                               @ DW_CHILDREN_no
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	62                              @ DW_AT_encoding
	.byte	11                              @ DW_FORM_data1
	.byte	11                              @ DW_AT_byte_size
	.byte	11                              @ DW_FORM_data1
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	5                               @ Abbreviation Code
	.byte	46                              @ DW_TAG_subprogram
	.byte	1                               @ DW_CHILDREN_yes
	.byte	17                              @ DW_AT_low_pc
	.byte	1                               @ DW_FORM_addr
	.byte	18                              @ DW_AT_high_pc
	.byte	6                               @ DW_FORM_data4
	.byte	64                              @ DW_AT_frame_base
	.byte	24                              @ DW_FORM_exprloc
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	58                              @ DW_AT_decl_file
	.byte	11                              @ DW_FORM_data1
	.byte	59                              @ DW_AT_decl_line
	.byte	11                              @ DW_FORM_data1
	.byte	39                              @ DW_AT_prototyped
	.byte	25                              @ DW_FORM_flag_present
	.byte	73                              @ DW_AT_type
	.byte	19                              @ DW_FORM_ref4
	.byte	63                              @ DW_AT_external
	.byte	25                              @ DW_FORM_flag_present
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	6                               @ Abbreviation Code
	.byte	5                               @ DW_TAG_formal_parameter
	.byte	0                               @ DW_CHILDREN_no
	.byte	2                               @ DW_AT_location
	.byte	24                              @ DW_FORM_exprloc
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	58                              @ DW_AT_decl_file
	.byte	11                              @ DW_FORM_data1
	.byte	59                              @ DW_AT_decl_line
	.byte	11                              @ DW_FORM_data1
	.byte	73                              @ DW_AT_type
	.byte	19                              @ DW_FORM_ref4
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	7                               @ Abbreviation Code
	.byte	52                              @ DW_TAG_variable
	.byte	0                               @ DW_CHILDREN_no
	.byte	2                               @ DW_AT_location
	.byte	24                              @ DW_FORM_exprloc
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	58                              @ DW_AT_decl_file
	.byte	11                              @ DW_FORM_data1
	.byte	59                              @ DW_AT_decl_line
	.byte	11                              @ DW_FORM_data1
	.byte	73                              @ DW_AT_type
	.byte	19                              @ DW_FORM_ref4
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	8                               @ Abbreviation Code
	.byte	46                              @ DW_TAG_subprogram
	.byte	1                               @ DW_CHILDREN_yes
	.byte	17                              @ DW_AT_low_pc
	.byte	1                               @ DW_FORM_addr
	.byte	18                              @ DW_AT_high_pc
	.byte	6                               @ DW_FORM_data4
	.byte	64                              @ DW_AT_frame_base
	.byte	24                              @ DW_FORM_exprloc
	.byte	3                               @ DW_AT_name
	.byte	14                              @ DW_FORM_strp
	.byte	58                              @ DW_AT_decl_file
	.byte	11                              @ DW_FORM_data1
	.byte	59                              @ DW_AT_decl_line
	.byte	11                              @ DW_FORM_data1
	.byte	39                              @ DW_AT_prototyped
	.byte	25                              @ DW_FORM_flag_present
	.byte	63                              @ DW_AT_external
	.byte	25                              @ DW_FORM_flag_present
	.byte	0                               @ EOM(1)
	.byte	0                               @ EOM(2)
	.byte	0                               @ EOM(3)
	.section	.debug_info,"",%progbits
.Lcu_begin0:
	.long	.Ldebug_info_end0-.Ldebug_info_start0 @ Length of Unit
.Ldebug_info_start0:
	.short	4                               @ DWARF version number
	.long	.debug_abbrev                   @ Offset Into Abbrev. Section
	.byte	4                               @ Address Size (in bytes)
	.byte	1                               @ Abbrev [1] 0xb:0xf1 DW_TAG_compile_unit
	.long	.Linfo_string0                  @ DW_AT_producer
	.short	29                              @ DW_AT_language
	.long	.Linfo_string1                  @ DW_AT_name
	.long	.Lline_table_start0             @ DW_AT_stmt_list
	.long	.Linfo_string2                  @ DW_AT_comp_dir
	.long	.Lfunc_begin0                   @ DW_AT_low_pc
	.long	.Lfunc_end2-.Lfunc_begin0       @ DW_AT_high_pc
	.byte	2                               @ Abbrev [2] 0x26:0x11 DW_TAG_variable
	.long	.Linfo_string3                  @ DW_AT_name
	.long	55                              @ DW_AT_type
                                        @ DW_AT_external
	.byte	1                               @ DW_AT_decl_file
	.byte	2                               @ DW_AT_decl_line
	.byte	5                               @ DW_AT_location
	.byte	3
	.long	RESULT
	.byte	3                               @ Abbrev [3] 0x37:0x5 DW_TAG_volatile_type
	.long	60                              @ DW_AT_type
	.byte	4                               @ Abbrev [4] 0x3c:0x7 DW_TAG_base_type
	.long	.Linfo_string4                  @ DW_AT_name
	.byte	5                               @ DW_AT_encoding
	.byte	4                               @ DW_AT_byte_size
	.byte	2                               @ Abbrev [2] 0x43:0x11 DW_TAG_variable
	.long	.Linfo_string5                  @ DW_AT_name
	.long	84                              @ DW_AT_type
                                        @ DW_AT_external
	.byte	1                               @ DW_AT_decl_file
	.byte	3                               @ DW_AT_decl_line
	.byte	5                               @ DW_AT_location
	.byte	3
	.long	FLAG
	.byte	4                               @ Abbrev [4] 0x54:0x7 DW_TAG_base_type
	.long	.Linfo_string6                  @ DW_AT_name
	.byte	2                               @ DW_AT_encoding
	.byte	1                               @ DW_AT_byte_size
	.byte	5                               @ Abbrev [5] 0x5b:0x32 DW_TAG_subprogram
	.long	.Lfunc_begin0                   @ DW_AT_low_pc
	.long	.Lfunc_end0-.Lfunc_begin0       @ DW_AT_high_pc
	.byte	1                               @ DW_AT_frame_base
	.byte	93
	.long	.Linfo_string7                  @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	5                               @ DW_AT_decl_line
                                        @ DW_AT_prototyped
	.long	60                              @ DW_AT_type
                                        @ DW_AT_external
	.byte	6                               @ Abbrev [6] 0x70:0xe DW_TAG_formal_parameter
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	4
	.long	.Linfo_string10                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	5                               @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	7                               @ Abbrev [7] 0x7e:0xe DW_TAG_variable
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	0
	.long	.Linfo_string11                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	6                               @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	0                               @ End Of Children Mark
	.byte	5                               @ Abbrev [5] 0x8d:0x40 DW_TAG_subprogram
	.long	.Lfunc_begin1                   @ DW_AT_low_pc
	.long	.Lfunc_end1-.Lfunc_begin1       @ DW_AT_high_pc
	.byte	1                               @ DW_AT_frame_base
	.byte	93
	.long	.Linfo_string8                  @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	10                              @ DW_AT_decl_line
                                        @ DW_AT_prototyped
	.long	60                              @ DW_AT_type
                                        @ DW_AT_external
	.byte	6                               @ Abbrev [6] 0xa2:0xe DW_TAG_formal_parameter
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	12
	.long	.Linfo_string10                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	10                              @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	7                               @ Abbrev [7] 0xb0:0xe DW_TAG_variable
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	8
	.long	.Linfo_string11                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	11                              @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	7                               @ Abbrev [7] 0xbe:0xe DW_TAG_variable
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	4
	.long	.Linfo_string12                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	12                              @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	0                               @ End Of Children Mark
	.byte	8                               @ Abbrev [8] 0xcd:0x2e DW_TAG_subprogram
	.long	.Lfunc_begin2                   @ DW_AT_low_pc
	.long	.Lfunc_end2-.Lfunc_begin2       @ DW_AT_high_pc
	.byte	1                               @ DW_AT_frame_base
	.byte	93
	.long	.Linfo_string9                  @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	16                              @ DW_AT_decl_line
                                        @ DW_AT_prototyped
                                        @ DW_AT_external
	.byte	7                               @ Abbrev [7] 0xde:0xe DW_TAG_variable
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	4
	.long	.Linfo_string13                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	17                              @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	7                               @ Abbrev [7] 0xec:0xe DW_TAG_variable
	.byte	2                               @ DW_AT_location
	.byte	145
	.byte	0
	.long	.Linfo_string14                 @ DW_AT_name
	.byte	1                               @ DW_AT_decl_file
	.byte	18                              @ DW_AT_decl_line
	.long	60                              @ DW_AT_type
	.byte	0                               @ End Of Children Mark
	.byte	0                               @ End Of Children Mark
.Ldebug_info_end0:
	.section	.debug_str,"MS",%progbits,1
.Linfo_string0:
	.asciz	"clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)" @ string offset=0
.Linfo_string1:
	.asciz	"C:\\Users\\User\\Documents\\Projects\\ProgrammingEmbeddedSystem\\ProgrammingEmbeddedSystem\\research\\experiments\\gdb/control.c" @ string offset=104
.Linfo_string2:
	.asciz	"C:/Users/User/Documents/Projects/ProgrammingEmbeddedSystem/ProgrammingEmbeddedSystem" @ string offset=224
.Linfo_string3:
	.asciz	"RESULT"                        @ string offset=309
.Linfo_string4:
	.asciz	"int"                           @ string offset=316
.Linfo_string5:
	.asciz	"FLAG"                          @ string offset=320
.Linfo_string6:
	.asciz	"_Bool"                         @ string offset=325
.Linfo_string7:
	.asciz	"increment"                     @ string offset=331
.Linfo_string8:
	.asciz	"worker"                        @ string offset=341
.Linfo_string9:
	.asciz	"entry"                         @ string offset=348
.Linfo_string10:
	.asciz	"x"                             @ string offset=354
.Linfo_string11:
	.asciz	"bumped"                        @ string offset=356
.Linfo_string12:
	.asciz	"total"                         @ string offset=363
.Linfo_string13:
	.asciz	"input"                         @ string offset=369
.Linfo_string14:
	.asciz	"output"                        @ string offset=375
	.ident	"clang version 22.1.7 (https://github.com/msys2/MINGW-packages b8f306ad57e0c8f3f15aed0dc809d7e3e8e2eee9)"
	.section	".note.GNU-stack","",%progbits
	.addrsig
	.addrsig_sym increment
	.addrsig_sym worker
	.addrsig_sym RESULT
	.addrsig_sym FLAG
	.eabi_attribute	30, 6	@ Tag_ABI_optimization_goals
	.section	.debug_line,"",%progbits
.Lline_table_start0:
