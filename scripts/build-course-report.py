# -*- coding: utf-8 -*-
"""Build the course report DOCX for NetBoard (template: 附件1)."""
import os

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING, WD_TAB_ALIGNMENT, WD_TAB_LEADER
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

PROJECT = r"G:\Java课程设计\NetBoard_Java21"
SHOTS = os.path.join(PROJECT, "docs", "screenshots")
FIGS = os.path.join(PROJECT, ".tmp-report")
OUT = os.path.join(PROJECT, "课程报告_08241150_佘洋阳.docx")

doc = Document()

# ---------------------------------------------------------------- base styles
section = doc.sections[0]
section.page_width = Cm(21)
section.page_height = Cm(29.7)
section.top_margin = Cm(2.54)
section.bottom_margin = Cm(2.54)
section.left_margin = Cm(3.17)
section.right_margin = Cm(3.17)
section.different_first_page_header_footer = True

normal = doc.styles["Normal"]
normal.font.name = "Times New Roman"
normal.font.size = Pt(12)
normal.element.rPr.rFonts.set(qn("w:eastAsia"), "宋体")
normal.paragraph_format.line_spacing = 1.5
normal.paragraph_format.space_after = Pt(0)
normal.paragraph_format.space_before = Pt(0)

for lvl, size in ((1, 16), (2, 14), (3, 12)):
    st = doc.styles[f"Heading {lvl}"]
    st.font.name = "Times New Roman"
    st.font.size = Pt(size)
    st.font.bold = True
    st.font.color.rgb = RGBColor(0, 0, 0)
    st.element.rPr.rFonts.set(qn("w:eastAsia"), "黑体")
    st.paragraph_format.space_before = Pt(18 if lvl == 1 else 12)
    st.paragraph_format.space_after = Pt(12 if lvl == 1 else 6)
    st.paragraph_format.line_spacing = 1.5
    st.paragraph_format.keep_with_next = True
    if lvl == 1:
        st.paragraph_format.page_break_before = True

# ---------------------------------------------------------------- field utils


def add_field(paragraph, instr, placeholder="1"):
    run = paragraph.add_run()
    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    code = OxmlElement("w:instrText")
    code.set(qn("xml:space"), "preserve")
    code.text = f" {instr} "
    sep = OxmlElement("w:fldChar")
    sep.set(qn("w:fldCharType"), "separate")
    text = OxmlElement("w:t")
    text.text = placeholder
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    run._r.append(begin)
    run._r.append(code)
    run._r.append(sep)
    run._r.append(text)
    run._r.append(end)


def update_fields_on_open():
    settings = doc.settings.element
    el = OxmlElement("w:updateFields")
    el.set(qn("w:val"), "true")
    settings.append(el)


# ---------------------------------------------------------------- text utils


def set_run(run, east="宋体", size=12, bold=None, color=None, ascii_font="Times New Roman"):
    run.font.name = ascii_font
    run._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), east)
    run.font.size = Pt(size)
    if bold is not None:
        run.bold = bold
    if color:
        run.font.color.rgb = RGBColor(*color)


def body(text, indent=True, size=12, align=WD_ALIGN_PARAGRAPH.JUSTIFY,
         spacing=1.5, before=0, after=0, bold=False, east="宋体"):
    p = doc.add_paragraph()
    p.alignment = align
    pf = p.paragraph_format
    pf.line_spacing = spacing
    pf.space_before = Pt(before)
    pf.space_after = Pt(after)
    if indent:
        pf.first_line_indent = Pt(size * 2)
    r = p.add_run(text)
    set_run(r, east=east, size=size, bold=bold)
    return p


def heading(text, level=1):
    p = doc.add_paragraph(style=f"Heading {level}")
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    if level == 1:
        p.paragraph_format.page_break_before = True
    r = p.add_run(text)
    set_run(r, east="黑体", size={1: 16, 2: 14, 3: 12}[level], bold=True, color=(0, 0, 0))
    return p


def plain_heading(text, size=20, after=18):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(6)
    p.paragraph_format.space_after = Pt(after)
    r = p.add_run(text)
    set_run(r, east="黑体", size=size, bold=True)
    return p


def page_break():
    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(0)
    run = p.add_run()
    br = OxmlElement("w:br")
    br.set(qn("w:type"), "page")
    run._r.append(br)


def shade(element, fill):
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    element.append(shd)


def cell_borders(cell, bottom=None):
    tcPr = cell._tc.get_or_add_tcPr()
    borders = OxmlElement("w:tcBorders")
    for side, spec in (bottom or {}).items():
        el = OxmlElement(f"w:{side}")
        for k, v in spec.items():
            el.set(qn(f"w:{k}"), str(v))
        borders.append(el)
    tcPr.append(borders)


def add_table(headers, rows, widths, caption=None, font_size=10, center_cols=None,
              header_fill="DCE6F2"):
    if caption:
        cap = doc.add_paragraph()
        cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
        cap.paragraph_format.space_before = Pt(6)
        cap.paragraph_format.space_after = Pt(3)
        cap.paragraph_format.keep_with_next = True
        r = cap.add_run(caption)
        set_run(r, size=10.5, bold=True)
    table = doc.add_table(rows=1, cols=len(headers))
    table.style = "Table Grid"
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    for i, w in enumerate(widths):
        table.columns[i].width = Cm(w)
    tblPr = table._tbl.tblPr
    mar = OxmlElement("w:tblCellMar")
    for _side, _val in (("top", 40), ("left", 90), ("bottom", 40), ("right", 90)):
        _el = OxmlElement(f"w:{_side}")
        _el.set(qn("w:w"), str(_val))
        _el.set(qn("w:type"), "dxa")
        mar.append(_el)
    _look = tblPr.find(qn("w:tblLook"))
    if _look is not None:
        _look.addprevious(mar)
    else:
        tblPr.append(mar)
    # header
    hdr = table.rows[0]
    trPr = hdr._tr.get_or_add_trPr()
    th = OxmlElement("w:tblHeader")
    th.set(qn("w:val"), "true")
    trPr.append(th)
    for i, h in enumerate(headers):
        cell = hdr.cells[i]
        cell.width = Cm(widths[i])
        cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
        shade(cell._tc.get_or_add_tcPr(), header_fill)
        p = cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.line_spacing = 1.0
        r = p.add_run(h)
        set_run(r, size=font_size, bold=True)
    center_cols = center_cols or []
    for row in rows:
        tr = table.add_row()
        trPr = tr._tr.get_or_add_trPr()
        cant = OxmlElement("w:cantSplit")
        cant.set(qn("w:val"), "true")
        trPr.append(cant)
        for i, val in enumerate(row):
            cell = tr.cells[i]
            cell.width = Cm(widths[i])
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            p = cell.paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER if i in center_cols else WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.line_spacing = 1.15
            p.paragraph_format.space_after = Pt(0)
            r = p.add_run(str(val))
            set_run(r, size=font_size)
    doc.add_paragraph().paragraph_format.space_after = Pt(3)
    return table


FIG_NO = [0]
TAB_NO = [0]


def figure(path, caption, width_cm=14.2):
    FIG_NO[0] += 1
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(6)
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.keep_with_next = True
    p.add_run().add_picture(path, width=Cm(width_cm))
    cap = doc.add_paragraph()
    cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
    cap.paragraph_format.space_after = Pt(8)
    r = cap.add_run(f"图 {FIG_NO[0]}  {caption}")
    set_run(r, size=10.5)


def code_block(text):
    p = doc.add_paragraph()
    pf = p.paragraph_format
    pf.line_spacing = 1.0
    pf.space_before = Pt(4)
    pf.space_after = Pt(6)
    pf.left_indent = Cm(0.4)
    pPr = p._p.get_or_add_pPr()
    shade(pPr, "F3F4F6")
    borders = OxmlElement("w:pBdr")
    for side in ("top", "left", "bottom", "right"):
        el = OxmlElement(f"w:{side}")
        el.set(qn("w:val"), "single")
        el.set(qn("w:sz"), "4")
        el.set(qn("w:space"), "4")
        el.set(qn("w:color"), "D1D5DB")
        borders.append(el)
    pPr.append(borders)
    lines = text.strip("\n").split("\n")
    for i, line in enumerate(lines):
        r = p.add_run(line if line else " ")
        set_run(r, east="宋体", size=9, ascii_font="Consolas")
        if i != len(lines) - 1:
            r.add_break()


def bullet(text, size=12):
    p = doc.add_paragraph()
    p.paragraph_format.left_indent = Cm(0.74)
    p.paragraph_format.first_line_indent = Cm(-0.37)
    p.paragraph_format.line_spacing = 1.5
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    r = p.add_run("• " + text)
    set_run(r, size=size)
    return p


# ---------------------------------------------------------------- header/footer
header = section.header.paragraphs[0]
header.alignment = WD_ALIGN_PARAGRAPH.RIGHT
hr = header.add_run("中国矿业大学计算机学院课程报告")
set_run(hr, size=9, color=(0x59, 0x59, 0x59))

footer = section.footer.paragraphs[0]
footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = footer.add_run("第 ")
set_run(r, size=9)
add_field(footer, "PAGE")
r = footer.add_run(" 页 / 共 ")
set_run(r, size=9)
add_field(footer, "NUMPAGES")
r = footer.add_run(" 页")
set_run(r, size=9)

# ---------------------------------------------------------------- cover page
for _ in range(2):
    doc.add_paragraph()

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = p.add_run("中国矿业大学计算机学院")
set_run(r, east="黑体", size=26, bold=True)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(6)
r = p.add_run("2024 级本科生课程报告")
set_run(r, east="黑体", size=20, bold=True)

for _ in range(3):
    doc.add_paragraph()

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = p.add_run("NetBoard")
set_run(r, east="黑体", size=32, bold=True, ascii_font="Arial")

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(4)
r = p.add_run("局域网协作任务看板系统")
set_run(r, east="黑体", size=24, bold=True)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_before = Pt(14)
r = p.add_run("——《Java语言及网络编程》课程设计报告")
set_run(r, east="楷体", size=16)

for _ in range(4):
    doc.add_paragraph()

info = [
    ("课程名称", "Java语言及网络编程"),
    ("学生姓名", "佘洋阳"),
    ("学　　号", "08241150"),
    ("专　　业", "数据科学与大数据技术"),
    ("任课教师", "杨　勇"),
    ("完成日期", "2026 年 11 月"),
]
for k, v in info:
    p = doc.add_paragraph()
    p.paragraph_format.left_indent = Cm(2.2)
    p.paragraph_format.line_spacing = 1.9
    p.paragraph_format.tab_stops.add_tab_stop(Cm(3.7), WD_TAB_ALIGNMENT.RIGHT)
    lr = p.add_run(k + "：")
    set_run(lr, east="黑体", size=14)
    p.add_run("\t")
    vr = p.add_run(v)
    set_run(vr, size=14)
    vr.underline = True
page_break()

# ---------------------------------------------------------------- TOC (static, page numbers injected by scripts/fill-toc.py)
import json
TOC_ITEMS = [
    ("摘要", 1),
    ("一、选题与需求分析", 1),
    ("1.1 选题背景与意义", 2),
    ("1.2 用户角色与业务场景", 2),
    ("1.3 功能需求", 2),
    ("1.4 非功能需求", 2),
    ("1.5 需求规格化与验收方式", 2),
    ("二、方案论证与系统设计", 1),
    ("2.1 技术选型与论证", 2),
    ("2.2 总体架构", 2),
    ("2.3 数据库设计", 2),
    ("2.4 REST 接口设计", 2),
    ("2.5 WebSocket 实时同步与断线恢复", 2),
    ("2.6 权限模型与任务流转设计", 2),
    ("2.7 前端交互与视觉设计", 2),
    ("三、系统实现", 1),
    ("3.1 开发环境与工程结构", 2),
    ("3.2 AI 工程化协作方式", 2),
    ("3.3 后端关键实现", 2),
    ("3.4 前端关键实现", 2),
    ("3.5 数据库迁移与一键启停", 2),
    ("四、系统验证与性能分析", 1),
    ("4.1 测试策略", 2),
    ("4.2 后端自动化测试", 2),
    ("4.3 前端测试与构建", 2),
    ("4.4 功能验收与界面", 2),
    ("4.5 性能与并发数据", 2),
    ("4.6 缺陷与修复记录", 2),
    ("4.7 达成情况分析", 2),
    ("五、总结与展望", 1),
    ("5.1 工作总结", 2),
    ("5.2 不足", 2),
    ("5.3 展望", 2),
    ("参考文献", 1),
    ("附录 A  运行说明与演示账号", 1),
]
TOC_FILE = os.path.join(PROJECT, ".tmp-report", "toc-pages.json")
try:
    with open(TOC_FILE, encoding="utf-8") as f:
        TOC_PAGES = json.load(f)
except Exception:
    TOC_PAGES = {}

plain_heading("目　　录", size=22, after=6)
for text, level in TOC_ITEMS:
    p = doc.add_paragraph()
    pf = p.paragraph_format
    pf.space_before = Pt(0)
    pf.space_after = Pt(0.5)
    pf.line_spacing = 1.05
    if level == 2:
        pf.left_indent = Cm(0.9)
    pf.tab_stops.add_tab_stop(Cm(14.3), WD_TAB_ALIGNMENT.RIGHT, WD_TAB_LEADER.DOTS)
    r = p.add_run(text)
    set_run(r, east="黑体" if level == 1 else "宋体", size=10.5, bold=(level == 1))
    pr = p.add_run("\t" + str(TOC_PAGES.get(text, "-")))
    set_run(pr, size=10.5, bold=(level == 1))

page_break()

# ---------------------------------------------------------------- abstract
plain_heading("摘　　要", size=18, after=12)

body("针对局域网内小团队任务协作中存在的公网工具数据外泄、多人同时修改互相覆盖、任务进展不透明等问题，"
     "本文设计并实现了一个可在内网单实例部署的协作任务看板系统 NetBoard。系统后端采用 Java 21 与 Spring Boot 3.5，"
     "使用 MySQL 8.4 持久化数据、Flyway 管理数据库迁移；前端采用 Vue 3、TypeScript 与 Element Plus。"
     "系统通过 WebSocket 按全局递增序号 boardSeq 广播任务变更，结合行级 version 乐观锁与条件更新解决并发写冲突，"
     "并在事务提交后才推送事件，保证客户端看到的数据与数据库一致。功能上实现了加入码注册与管理员审核、"
     "管理员/成员两类角色隔离、以及“管理员创建—成员认领—提交审核—通过/打回”的任务流转闭环，"
     "并配套评论、个人资料、审计日志与管理后台。")
body("系统验证采用自动化测试与浏览器实测相结合的方式：后端 61 个 JUnit 测试、前端 7 个 Vitest 用例全部通过；"
     "600 次并发写请求零失败，p95 延迟 32 ms；在 1280×800 分辨率下完成登录、认领、提交、审核、打回等全流程操作。"
     "实践表明，该方案能够以较低部署成本满足局域网团队的实时协作需求，并为并发控制与断线恢复提供了可复用的实现思路。")

kw = doc.add_paragraph()
kw.paragraph_format.space_before = Pt(12)
kw.paragraph_format.line_spacing = 1.5
r = kw.add_run("关键词：")
set_run(r, east="黑体", size=12, bold=True)
r = kw.add_run("Java；Spring Boot；WebSocket；乐观锁；RBAC；任务看板")
set_run(r, size=12)

# ---------------------------------------------------------------- chapter 1
heading("一、选题与需求分析", 1)
heading("1.1 选题背景与意义", 2)
body("课程设计选题来源于局域网内小团队的日常协作场景。班级项目组、实验室小组往往几个人共用一台或几台机器，"
     "任务分工靠聊天记录和口头约定，容易出现“谁在做、做到哪一步、是否已经检查过”说不清的问题。"
     "市面上成熟的项目管理工具大多部署在公网，注册即上传数据，对于学校实验室、内网机房等环境并不合适；"
     "而 Excel 或在线文档虽然可以共享，却缺少并发控制与实时提醒，两个人同时修改同一行时后保存者会覆盖前者。")
body("因此，本项目希望实现一个“装在内网、打开浏览器就能用”的任务看板：它应当具备清晰的账号与权限边界，"
     "支持多人实时看到同一块看板，能够在两人同时操作时明确地告知冲突，并且在没有外网的情况下也能完整运行。"
     "从课程角度看，这个题目同时覆盖了 Java 网络编程、HTTP 与 WebSocket 协议、数据库事务与并发控制、"
     "前端工程化等知识点，具有较好的综合性和可演示性。")

heading("1.2 用户角色与业务场景", 2)
body("系统只有一块看板，但区分两类角色。管理员负责“编排队列与把关质量”：创建任务、指定负责人、审核新成员、"
     "审核成员提交的成果、维护成员状态，并能查看审计日志。成员负责“认领与推进”：在待处理列中挑选任务认领，"
     "推进进度，完成后提交管理员审核；成员只能操作与自己相关的任务，不能创建或删除任务。")
body("典型场景如下：项目组周一由管理员创建若干任务放入“待处理”；成员进入看板后点“认领任务”，任务自动指派给自己并进入“进行中”；"
     "成员把进度推进到 100% 后点“提交管理员审核”，任务进入“待审核”；管理员检查后点“通过”，任务进入“已完成”，"
     "或点“打回”并填写原因，任务回到“进行中”，原因以评论形式留在任务里。整个过程其他在线成员无需刷新即可看到变化。")

heading("1.3 功能需求", 2)
body("在需求分析阶段，我把“要做什么”整理为可验收的功能条目，写入 docs/SPEC.md 与 docs/API-V2.md，"
     "作为后续设计与测试的共同依据。核心功能需求见表 1。")
add_table(
    ["编号", "功能需求", "验收标准"],
    [
        ["FR-01", "加入码注册与登录", "注册必须填写组织加入码；新账号为 PENDING，管理员审核通过后才能登录"],
        ["FR-02", "角色与权限", "ADMIN 可管理全部任务与账号；MEMBER 只能推进指派给自己的任务"],
        ["FR-03", "任务管理", "管理员可新建、编辑、删除任务，字段含标题、描述、负责人、优先级、截止日期、标签、进度"],
        ["FR-04", "四列看板", "待处理、进行中、待审核、已完成四列展示，支持拖拽换列与搜索、筛选"],
        ["FR-05", "任务认领", "成员认领“待处理且未指派”的任务，自动指派给自己并进入进行中"],
        ["FR-06", "提交审核", "负责人将进度推进到 100% 后提交，任务进入待审核；未完成不可提交"],
        ["FR-07", "审核通过/打回", "管理员可通过或打回；打回必须填写原因并写入评论，任务回到进行中"],
        ["FR-08", "实时同步", "任务变更在事务提交后按 boardSeq 广播，其他客户端无需刷新即可更新"],
        ["FR-09", "断线恢复", "连接断开后按 1/2/4/8/10 s 退避重连；检测到序号缺口时自动拉取快照"],
        ["FR-10", "评论与审计", "有权限的用户可评论；认领、提交、通过、打回等动作写入审计日志"],
        ["FR-11", "个人资料", "用户可修改昵称、部门、邮箱、手机、简介，并可修改密码"],
        ["FR-12", "管理后台", "运营概览、注册审核、成员管理、任务总览、审计日志、系统设置六个页面"],
    ],
    [2.0, 4.8, 7.8],
    caption="表 1  核心功能需求",
    center_cols=[0],
)

heading("1.4 非功能需求", 2)
bullet("性能：单实例支持 20 个在线会话与 200 条任务；典型写操作在局域网内应在 100 ms 量级完成。")
bullet("安全：密码使用 BCrypt 存储；会话 token 只在内存保存摘要；数据库口令、加入码、管理员口令全部来自环境变量；"
       "HTTP 与 WebSocket 均校验 Origin 白名单；前端不使用 v-html，避免注入。")
bullet("可靠性：任务写入与序号分配在同一事务内完成，事务提交后才广播；服务重启后数据不丢失；"
       "WebSocket 断线后能自动重连并补齐数据。")
bullet("兼容性：至少支持 1280×800 分辨率下的完整操作，支持暗色主题，前端构建产物可通过 Nginx 或 Spring Boot 静态资源托管。")

heading("1.5 需求规格化与验收方式", 2)
body("本项目把需求文档当作“可执行的规格”使用：docs/SPEC.md 描述业务规则与协议，docs/API-V2.md 固定请求/响应字段与错误码，"
     "docs/TEST_CASES.md 把每条需求映射为可执行的测试用例。这样做的原因是，若只写“实现一个看板”，"
     "实现与验收之间会留下大量模糊地带；而把字段长度、状态机、错误码、并发语义写清楚后，"
     "测试可以直接按条目验收，前后端也能并行开发而不互相猜测。")
body("验收分为四层：JUnit 集成测试验证接口与权限；Vitest 验证前端序号算法；浏览器双角色实测验证交互；"
     "以及并发脚本验证性能与广播一致性。只有四层都通过，对应需求才标记为完成。")

# ---------------------------------------------------------------- chapter 2
heading("二、方案论证与系统设计", 1)
heading("2.1 技术选型与论证", 2)
body("选型遵循三个原则：与课程知识衔接、能在单机隔离环境运行、便于演示与测试。具体选择与备选方案对比如表 2。")
add_table(
    ["层次", "选择", "备选方案", "选择理由"],
    [
        ["后端", "Java 21 + Spring Boot 3.5", "Node.js + Express", "课程以 Java 为主；Spring 生态对 Web、WebSocket、JPA、校验、测试支持完整"],
        ["数据库", "MySQL 8.4 LTS", "H2、PostgreSQL", "课程要求关系型数据库；MySQL 部署普遍、支持事务与行锁，便于演示并发控制"],
        ["前端", "Vue 3 + TypeScript + Element Plus", "React + Ant Design", "组合式 API 易读；Element Plus 组件齐全，适合快速构建管理界面"],
        ["实时通道", "WebSocket（原生 Handler）", "SSE、轮询", "双向通信、可做 AUTH 与心跳；原生 Handler 便于展示协议细节"],
        ["构建与迁移", "Maven、Vite、Flyway", "Gradle、Webpack、手工 SQL", "Maven 与课程一致；Flyway 保证迁移可重复、可审计"],
        ["部署形态", "单实例，内嵌 Tomcat", "前后端分离多实例", "局域网小团队无需水平扩展；单实例可简化会话与广播的一致性"],
    ],
    [2.2, 4.3, 3.6, 4.5],
    caption="表 2  技术选型对比",
    center_cols=[0],
)
body("需要说明的是，本项目没有引入 Redis、消息队列或网关。原因是当前规模（20 人在线、200 条任务）下，"
     "单实例 + 内存会话 + 数据库行锁已经足够，额外组件只会增加部署复杂度。这一取舍也带来明确限制："
     "服务重启后内存会话失效，需要重新登录；系统不能直接横向扩展。这两点在第五章的“不足与展望”中进一步讨论。")

heading("2.2 总体架构", 2)
body("系统采用浏览器/服务器结构，分为表现层、接口层、业务层、持久层与数据层，总体架构如图 1 所示。"
     "浏览器端负责页面渲染、交互与 WebSocket 客户端；后端在同一个 Spring Boot 进程中同时提供 REST 接口与 WebSocket 端点；"
     "MySQL 保存用户、任务、评论、审计与看板序号。")
figure(os.path.join(FIGS, "fig-arch.png"), "系统总体架构", 14.4)
body("一次典型的写操作路径是：浏览器携带 Bearer token 调用 REST 接口；鉴权拦截器校验会话并解析出当前用户；"
     "控制器完成参数校验后调用业务层；业务层在事务内锁定看板序号行、执行条件更新、写入审计；"
     "事务提交后，控制器把事件交给 WebSocket 广播器，按 boardSeq 推送给所有已认证连接。"
     "把广播放在事务提交之后，是为了避免“数据库回滚了但消息已经发出去”的不一致。")

heading("2.3 数据库设计", 2)
body("数据库使用 utf8mb4 字符集，共 5 张表：users 保存账号与角色状态；tasks 保存任务及行级版本号；"
     "comments 保存任务评论；audit_log 记录关键动作；board_state 只有一行，用于分配全局递增序号。表 3 给出了主要字段与约束。")
add_table(
    ["表名", "用途", "关键字段", "约束与索引"],
    [
        ["users", "账号、角色与审核状态", "id、username、password_hash、nickname、role、status、department", "username 唯一；status/role 建索引"],
        ["tasks", "任务主体", "id、title、description、status、priority、assignee_user_id、progress、tags、version", "主键 id；status、updated_at 建索引"],
        ["comments", "任务评论", "id、task_id、user_id、author、content、created_at", "task_id + created_at 联合索引"],
        ["audit_log", "操作审计", "id、event_type、task_id、task_title、actor、actor_role、board_seq", "created_at、task_id 建索引"],
        ["board_state", "全局序号", "id（固定为 1）、board_seq", "单行记录，事务内以行锁更新"],
    ],
    [2.6, 3.6, 4.8, 3.6],
    caption="表 3  数据库表设计",
    center_cols=[0],
)
body("任务表没有使用 JPA 的 @Version 注解，而是把 version 作为普通列，通过“条件 UPDATE + 影响行数”实现乐观锁。"
     "这样做的直接好处是版本号从 1 开始且完全由业务控制，客户端看到的 version 与数据库一致；"
     "同时可以在同一条 SQL 中附加状态条件，例如“只有状态为 REVIEW 且版本匹配时才允许审核”，"
     "把并发控制与状态机校验合并为一次原子操作。数据库结构通过 Flyway 的 V1、V2、V3 三个迁移脚本演进，"
     "分别完成基础表、UUID 列类型修正、账号与评论及 RBAC 字段扩展。")

heading("2.4 REST 接口设计", 2)
body("接口遵循统一约定：成功返回 JSON；失败返回 {code, message, details}，其中 code 为稳定的业务错误码，"
     "details 携带定位信息（如冲突时的 currentTask、字段校验时的 fields）。主要接口见表 4。")
add_table(
    ["分组", "方法与路径", "权限", "说明"],
    [
        ["认证", "POST /api/auth/register", "公开（限流）", "加入码注册，创建 PENDING 账号"],
        ["认证", "POST /api/auth/login", "公开（限流）", "返回 Bearer token 与用户信息"],
        ["认证", "GET /api/auth/me、POST /logout", "登录", "查询当前用户、注销会话"],
        ["资料", "PATCH /api/profile、POST /api/profile/password", "登录", "修改资料、修改密码"],
        ["任务", "GET /api/tasks、GET /api/tasks/{id}", "登录", "返回任务列表与 boardSeq、单任务"],
        ["任务", "POST /api/tasks、PATCH /api/tasks/{id}、DELETE", "ADMIN / 字段级", "新建、修改、删除；成员仅可改进度"],
        ["流转", "POST /api/tasks/{id}/claim", "MEMBER", "认领待处理任务"],
        ["流转", "POST /api/tasks/{id}/submit", "负责人", "进度 100% 后提交审核"],
        ["流转", "POST /api/tasks/{id}/review", "ADMIN", "通过或打回（可带原因）"],
        ["评论", "GET/POST /api/tasks/{id}/comments", "管理员或负责人", "查看、发表评论"],
        ["管理", "GET /api/admin/overview、users、audit、settings 等", "ADMIN", "概览、成员审核、审计、只读配置"],
        ["运维", "GET /api/health", "公开", "健康检查，数据库不可用时返回 503"],
    ],
    [1.6, 6.4, 2.8, 3.8],
    caption="表 4  主要 REST 接口",
    center_cols=[0, 2],
)

heading("2.5 WebSocket 实时同步与断线恢复", 2)
body("实时同步的核心是“有序”。如果只广播任务对象，客户端无法判断自己是否漏掉了一条消息。"
     "因此每次写操作都会在同一事务内从 board_state 取得一个单调递增的 boardSeq，并随事件一起下发。"
     "客户端维护本地 boardSeq，按以下规则处理收到的消息：序号小于等于本地值说明是重复或过期消息，直接忽略；"
     "序号恰好等于本地值加一说明连续，应用该事件并推进本地序号；序号大于本地值加一说明中间有缺口，"
     "此时不应用事件，而是重新拉取一次全量快照。")
body("连接建立后，客户端必须在 5 秒内发送 AUTH 帧，服务端校验 token 后返回 AUTH_OK（携带当前 boardSeq 与在线人数），"
     "随后才开始推送任务事件。连接断开时，客户端按 1、2、4、8、10 秒的退避序列重连，成功后重新 AUTH 并拉取快照。"
     "服务端对已验证的连接使用发送缓冲区按序号连续发送；若某个序号在 2 秒内仍未准备好，则下发 RESYNC_REQUIRED 并关闭连接，"
     "让客户端走快照恢复流程，避免客户端长时间停在错误状态。")

heading("2.6 权限模型与任务流转设计", 2)
body("权限模型采用 RBAC：角色只有 ADMIN 与 MEMBER 两种，账号状态有 PENDING、ACTIVE、DISABLED、REJECTED 四种。"
     "新注册账号默认为 PENDING，只有 ACTIVE 账号可以登录。表 5 给出了主要能力矩阵。")
add_table(
    ["能力", "管理员 ADMIN", "成员 MEMBER"],
    [
        ["查看看板与任务", "可以", "可以"],
        ["新建 / 编辑 / 删除任务", "可以", "不可以"],
        ["认领待处理任务", "不可以", "可以（限未指派任务）"],
        ["推进本人任务进度", "可以", "可以（仅 progress）"],
        ["提交审核", "不可以", "可以（限本人负责且进度 100%）"],
        ["审核通过 / 打回", "可以", "不可以"],
        ["评论", "任意任务", "仅本人负责的任务"],
        ["注册审核、成员管理、审计", "可以", "不可以"],
    ],
    [6.0, 4.2, 4.4],
    caption="表 5  角色能力矩阵",
    center_cols=[1, 2],
)
body("任务流转是本系统与普通看板最大的区别。最初版本允许成员直接修改任务状态，实际演示时发现成员可以把任务直接改为“已完成”，"
     "绕过了检查环节。为此把状态变更收敛为三个专用接口，普通 PATCH 对成员只开放 progress，"
     "并让每个接口都带上“版本 + 当前状态”的双重条件。流转过程如图 2 所示。")
figure(os.path.join(FIGS, "fig-flow.png"), "任务流转与状态机", 14.4)
body("以认领为例，条件更新同时要求任务为 TODO、负责人为空且版本匹配：只要有一个条件不满足，影响行数就是 0，"
     "上层据此返回 409 TASK_STATE_INVALID 并附上最新任务。这样即使两个人同时点“认领”，也只有一个能成功，"
     "另一个会收到明确提示，而不是产生两个负责人。审核接口同理，只有待审核状态才能被通过或打回，"
     "通过后进入 DONE，打回后回到 DOING 并把原因写成管理员评论。")

heading("2.7 前端交互与视觉设计", 2)
body("前端没有沿用常见的“顶栏 + 侧栏 + 三列表格”模板，而是围绕任务流转动线重新组织：顶部是品牌与实时同步状态，"
     "左侧是工作区导航与当前用户，主区域是可筛选的四列看板，右侧是任务详情抽屉。"
     "看板卡片直接承载关键动作按钮：待认领卡片显示“认领任务”，本人进行中的卡片显示“提交审核”，"
     "管理员的待审核卡片显示“通过”“打回”，用户不需要先打开详情再找操作入口。")
body("视觉上使用一套 CSS 变量定义品牌色、表面色、边框与状态色（待处理灰、进行中蓝、待审核琥珀、已完成绿），"
     "同时提供暗色主题；图标与标签使用浅色底衬托。管理后台采用独立侧栏布局，与成员看板在信息密度上区分开。"
     "响应式方面，宽度小于 1120 像素时四列改为两列，小于 760 像素时改为单列并收起侧栏，保证 1280×800 的教室投影环境完整可用。")

# ---------------------------------------------------------------- chapter 3
heading("三、系统实现", 1)
heading("3.1 开发环境与工程结构", 2)
body("开发与运行环境如表 6 所示。为了满足“隔离”的要求，JDK、Maven、MySQL 都放在项目的 .tools 目录，"
     "数据库使用 127.0.0.1:3307 的独立实例，数据目录在 .local/mysql-data；所有口令通过 .env 注入，"
     "没有修改系统 PATH，也没有安装系统服务。这样课程结束后删除项目目录即可清理干净。")
add_table(
    ["类别", "软件 / 组件", "版本或说明"],
    [
        ["操作系统", "Windows 11", "开发与演示环境"],
        ["JDK", "Eclipse Temurin JDK", "21.0.13"],
        ["构建", "Apache Maven", "3.9.9"],
        ["后端框架", "Spring Boot（Web、WebSocket、Data JPA、Validation）", "3.5.16"],
        ["数据库", "MySQL Community Server", "8.4.0"],
        ["数据库迁移", "Flyway", "随 Spring Boot 集成"],
        ["前端", "Vue 3、TypeScript、Vite、Pinia、Element Plus", "Vue 3.5 / Vite 5.4 / Element Plus 2.8"],
        ["测试", "JUnit 5、MockMvc、JDK HttpClient、Vitest", "随项目依赖"],
        ["运行端口", "后端 127.0.0.1:8081，前端 127.0.0.1:5174，MySQL 3307", "可用环境变量覆盖"],
    ],
    [2.6, 7.2, 4.8],
    caption="表 6  开发与运行环境",
    center_cols=[0],
)
body("后端按照职责分为 config、domain、repository、service、web、ws、security、validation、exception、dto 等包；"
     "前端分为 api、stores、composables、components、views、styles 等目录；数据库迁移放在 resources/db/migration；"
     "scripts 目录保存启动、停止、造数、压测与广播检查脚本；docs 目录保存规格、契约、测试报告与截图。")

heading("3.2 AI 工程化协作方式", 2)
body("本次开发借助了 AI 编码智能体（DeepSeek Harness）辅助完成部分实现与排错。与“把需求丢给模型生成代码”不同，"
     "实际采用的是规约驱动的协作方式：先由我完成需求分析与技术选型，把要做什么写成 SPEC.md 与 API-V2.md；"
     "再由智能体在明确边界内实现后端或前端模块；对数据库迁移、权限判断、并发控制等高风险改动坚持人工复核；"
     "最后用测试与浏览器验收作为“评测集”，不通过就回到规格修改边界。")
body("这种方式的收益是并行：例如后端 RBAC 改造与前端新界面可以同时推进；代价是必须把接口字段、错误码、按钮行为写得很细，"
     "否则联调时会出现“字段名不一致”“按钮调用错接口”等返工。项目中的 docs/API-V2.md 就是为此沉淀的契约文件，"
     "它既是开发依据，也是验收清单。")

heading("3.3 后端关键实现", 2)
body("（1）分层与统一异常。控制器只做参数绑定与权限入口，业务规则集中在 Service；所有业务异常通过 ApiException 抛出，"
     "由全局异常处理器转换为 {code, message, details}。参数校验使用 Bean Validation 与自定义的 Unicode 码点长度校验，"
     "保证中文标题按字符而不是字节计数。")
body("（2）乐观锁与条件更新。任务更新、认领、提交、审核都使用一条带条件的 UPDATE，并通过影响行数判断是否成功。"
     "核心写法如下（节选）：")
code_block(
    """@Modifying(clearAutomatically = true, flushAutomatically = true)
@Query(\"\"\"update TaskEntity t
              set t.status = :status, t.progress = :progress,
                  t.version = t.version + 1,
                  t.updatedAt = :now, t.updatedBy = :actor
            where t.id = :id
              and t.version = :expectedVersion
              and t.status = :expectedStatus\"\"\")
int reviewIfInReview(@Param("id") String id, ...);"""
)
body("若影响行数为 0，Service 会重新读取当前任务：任务不存在返回 404；版本不一致返回 409 VERSION_CONFLICT 并附带 currentTask；"
     "状态不符合流转条件返回 409 TASK_STATE_INVALID。前端收到 409 后直接用 currentTask 覆盖本地快照，提示用户重试，"
     "而不是显示一个无法理解的错误。")
body("（3）序号分配与提交后广播。写操作开始后先锁定 board_state 的唯一一行并加一，得到本次事件的 boardSeq；"
     "随后执行任务写入与审计写入；事务提交后由控制器调用广播器。因为所有写操作都要先取号，写事务在数据库层面被串行化，"
     "这牺牲了一点吞吐，但换来了“序号顺序 = 提交顺序”的强保证，客户端才能用序号判断缺口。")
body("（4）认证与账号审核。注册时校验加入码（常量时间比较）与用户名唯一性，密码用 BCrypt 生成摘要后入库，账号状态为 PENDING；"
     "管理员在后台通过或拒绝。登录成功后生成随机 token，内存中只保存其 SHA-256 摘要与过期时间，"
     "HTTP 与 WebSocket 都校验同一份会话。管理员账号在首次启动时由环境变量创建，避免把默认口令写死在代码或数据库脚本里。")
body("（5）评论、审计与限流。评论只允许管理员或任务负责人访问；认领、提交、通过、打回等动作会写入审计日志，"
     "包含操作者、角色、任务标题与 boardSeq，管理后台可按类型筛选。登录与注册按 IP 做简单限流，超过阈值返回 429，"
     "防止课堂演示时被脚本误刷。")

heading("3.4 前端关键实现", 2)
body("前端使用 Pinia 管理两个 store：auth 保存当前用户与 token，board 保存任务、boardSeq、在线成员与连接状态。"
     "WebSocket 被封装为 useBoardSocket 组合式函数，负责建立连接、首帧 AUTH、心跳、重连与事件分发。"
     "序号应用算法是前端最核心的一段逻辑：")
code_block(
    """applyEnvelope(env: WsEnvelope): 'applied' | 'ignored' | 'gap' {
  if (!env.boardSeq || env.boardSeq <= this.boardSeq) return 'ignored'
  if (env.boardSeq > this.boardSeq + 1) return 'gap'
  if (env.type === 'TASK_CREATED' || env.type === 'TASK_UPDATED') {
    this.upsert(env.payload.task)
  } else if (env.type === 'TASK_DELETED') {
    this.remove(env.payload.taskId)
  }
  this.boardSeq = env.boardSeq
  return 'applied'
}"""
)
body("当返回 gap 时，组合式函数会调用 loadSnapshot 重新拉取全量任务，并用服务端返回的 boardSeq 重置本地序号。"
     "UI 层根据当前用户角色决定按钮是否出现：成员看不到“新建任务”，非负责人看不到编辑入口，"
     "管理员在待审核卡片上看到“通过/打回”。这种“按角色渲染 + 后端强制校验”的双层控制，"
     "保证即使有人手动调接口也无法越权。")
body("样式上使用设计令牌统一颜色、圆角与阴影，配合 Element Plus 的 CSS 变量实现暗色主题；"
     "看板列头使用浅色底区分状态，卡片展示优先级、标签、负责人、截止日期、进度与评论数。"
     "构建时先执行 vue-tsc 类型检查，再由 Vite 打包，产物 gzip 后主包约 353 kB。")

heading("3.5 数据库迁移与一键启停", 2)
body("数据库结构由 Flyway 管理：V1 建基础表，V2 修正 UUID 列类型，V3 增加 users、comments 与 RBAC 字段。"
     "每次启动时 Flyway 会比较 schema_history 与脚本版本，自动执行未应用的迁移，避免手工改表导致环境不一致。")
body("为降低演示成本，项目提供 start-all.ps1 与 stop-all.ps1：前者检查并启动 MySQL、后端与前端，"
     "等待健康检查通过后把真实监听端口的 PID 写入状态文件；后者按 PID 与端口双重匹配停止进程，"
     "并优先用 mysqladmin 优雅关闭数据库。根目录还提供两个 .cmd 包装脚本，双击即可启动或停止。"
     "另外提供 seed-demo.ps1 生成演示数据、perf-check.mjs 做并发压测、ws-broadcast-check.mjs 验证双端广播。")

# ---------------------------------------------------------------- chapter 4
heading("四、系统验证与性能分析", 1)
heading("4.1 测试策略", 2)
body("验证遵循“测试金字塔”：底层是 JUnit 集成测试，覆盖接口、权限、并发与 WebSocket；中层是前端单元测试，"
     "重点验证序号算法；顶层是浏览器双角色实测，验证真实交互与视觉；此外用 Node 脚本做并发压测与广播一致性检查。"
     "所有测试命令与结果都记录在 docs/TEST_REPORT.md 中，保证可复现。")

heading("4.2 后端自动化测试", 2)
body("后端使用 Spring Boot Test + MockMvc，测试库为独立的 netboard_test，每个用例开始前清空任务与审计并把 board_seq 归零。"
     "WebSocket 测试使用随机端口启动真实服务，通过 JDK HttpClient 建立连接。执行 mvn test 的结果为 61 个测试全部通过，"
     "覆盖 11 个测试类，见表 7。")
add_table(
    ["测试类", "用例数", "覆盖内容"],
    [
        ["AuthApiTest", "11", "注册、登录、PENDING/DISABLED 限制、登出、当前用户"],
        ["AuthRateLimitTest", "2", "登录失败限流与正常登录"],
        ["AdminApiTest", "9", "概览、审核、禁用/启用、改角色、自身与最后管理员保护、审计、设置"],
        ["CommentApiTest", "5", "评论权限、内容校验、评论不推进任务版本"],
        ["TaskRbacTest", "7", "成员禁止建/删任务、字段级 403、负责人变更后权限转移"],
        ["TaskApiTest", "9", "CRUD、版本冲突、404、校验、boardSeq 单调"],
        ["TaskConflictTest", "3", "30 轮并发写仅一个成功、失败写不推进序号"],
        ["TaskLimitTest", "1", "超过 200 条任务上限"],
        ["WorkflowTest", "9", "认领、提交、通过、打回及非法状态流转"],
        ["WebSocketIntegrationTest", "4", "鉴权、广播、心跳、坏报文与错 token"],
        ["WebSocketAuthTimeoutTest", "1", "未在 5 秒内认证则关闭连接"],
    ],
    [5.2, 2.0, 7.4],
    caption="表 7  后端测试覆盖",
    center_cols=[0, 1],
)

heading("4.3 前端测试与构建", 2)
body("前端使用 Vitest 对 board store 的序号算法编写了 7 个用例：连续序号应用创建事件、重复与过期序号忽略、"
     "缺口不修改状态、删除事件、PRESENCE/AUTH_OK/PONG 不参与序号、同优先级排序、我的任务过滤。"
     "执行 npx vitest run 全部通过；npm run build 先通过 vue-tsc 类型检查，再生成生产构建。")

heading("4.4 功能验收与界面", 2)
body("在 1280×800 的浏览器窗口中，分别以管理员和成员身份完成登录、看板浏览、认领、提交、审核、打回、评论、"
     "个人资料修改与后台审核等操作，关键结果见表 8，界面截图见图 3 至图 7。")
add_table(
    ["验收项", "实际操作与结果"],
    [
        ["注册与审核", "填写加入码与资料后进入待审核；管理后台“注册审核”通过后成员可登录"],
        ["角色隔离", "成员无“新建任务”和后台入口；打开他人任务提示只能查看；调用创建接口返回 403"],
        ["认领", "成员点“认领任务”后任务进入进行中、负责人变为本人，其他在线窗口实时更新"],
        ["提交审核", "进度调到 100% 后按钮可用，提交后进入待审核（version 递增）"],
        ["审核通过", "管理员点“通过”后任务进入已完成，提示成功，审计记录 TASK_APPROVED"],
        ["审核打回", "管理员填写原因后任务回到进行中，原因以管理员评论展示，审计记录 TASK_REJECTED"],
        ["实时同步", "双窗口操作互不刷新即可看到对方变更；断线后显示重连并自动恢复"],
        ["并发冲突", "两个客户端同时修改同一任务，后提交者收到 409 并同步最新版本"],
    ],
    [3.4, 11.2],
    caption="表 8  功能验收结果",
    center_cols=[0],
)
figure(os.path.join(SHOTS, "v2-login.png"), "登录页面：分屏品牌区与登录表单", 14.2)
figure(os.path.join(SHOTS, "v3-board-admin.png"), "管理员看板：四列、统计条与审核按钮", 14.2)
figure(os.path.join(SHOTS, "v3-member-submitted.png"), "成员详情抽屉：认领后推进进度并提交审核", 14.2)
figure(os.path.join(SHOTS, "v2-admin-approvals.png"), "管理后台：注册审核", 14.2)
figure(os.path.join(SHOTS, "v3-member-rejected.png"), "成员查看打回原因并可再次提交", 14.2)

heading("4.5 性能与并发数据", 2)
body("性能测试使用 perf-check.mjs，模拟 10 个会话、每个会话 20 轮“创建任务—更新任务—删除任务”，共 600 次写请求，"
     "统计成功率与延迟分位。结果为：600 次请求全部成功，总耗时 1108 ms，约 541 次/秒；"
     "p50 延迟 17 ms，p95 延迟 32 ms，最大 47 ms。")
body("这组数据说明，在单机、单实例、所有写操作串行取号的条件下，系统仍能满足课堂演示与小型团队使用。"
     "延迟主要来自事务提交与取号时的行锁竞争，而不是网络或序列化；若需要更高吞吐，可以把序号分配改为分段号段或引入消息队列，"
     "但这会牺牲“全局连续”的简单性，因此当前版本没有采用。")
body("广播一致性由 ws-broadcast-check.mjs 验证：两个独立 WebSocket 连接同时在线，创建一个任务后两端收到同一 eventId、"
     "同一 boardSeq 的 TASK_CREATED 事件，证明广播是按提交后的事件分发而不是各连接自行猜测。")

heading("4.6 缺陷与修复记录", 2)
body("开发过程中出现并修复了若干典型问题，选取其中 6 条记录如表 9。这些缺陷大多不是语法错误，而是环境、协议与并发边界问题，"
     "也说明“写完代码”与“系统可用”之间需要充分的验证。")
add_table(
    ["编号", "现象", "原因", "修复方式"],
    [
        ["BUG-01", "测试全部返回“加入码不正确”", "环境变量优先级高于测试配置文件", "测试基类用 @TestPropertySource 固定加入码"],
        ["BUG-02", "新连接收到的首个事件被判为缺口而反复拉取", "连接认证时未把快照序号同步给发送缓冲", "认证时 synchronizeSequence(boardSeq)"],
        ["BUG-03", "任务中文写入数据库后变成问号", "PowerShell 默认按 ANSI 编码发送 JSON", "显式 UTF-8 字节与 charset"],
        ["BUG-04", "构建时 esbuild 报 spawn EPERM", "沙箱与系统临时目录权限限制", "把 TEMP 指向项目内目录"],
        ["BUG-05", "8080 端口被占用导致启动失败", "环境已有其他进程监听", "改用 8081 并支持环境变量覆盖"],
        ["BUG-06", "成员打开他人任务时评论请求 403", "评论区未按权限隐藏", "按 canComment 渲染并给出说明"],
    ],
    [1.8, 4.6, 4.0, 4.2],
    caption="表 9  典型缺陷与修复",
    center_cols=[0],
)

heading("4.7 达成情况分析", 2)
body("对照第一章的功能需求，FR-01 至 FR-12 均已实现并通过自动化或浏览器验收。与最初设想的界面相比，"
     "实现中增加了“待审核”列：预期界面本身就是四列，而原始规格只定义了 TODO/DOING/DONE 三态，"
     "因此通过 ADR-0002 把 REVIEW 作为兼容扩展引入，并保证原有三态流程仍可工作；"
     "预期界面中的标签、进度与评论也已纳入任务模型。管理后台、注册审核、角色权限属于在原需求之外的扩展，"
     "用于满足“管理和成员功能不同、注册需审核”的新要求。")
body("非功能需求方面：性能达到 600 次并发写零失败、p95 32 ms；安全上完成 BCrypt、token 摘要、Origin 白名单、"
     "仅绑定 127.0.0.1；可靠性上完成断线重连、序号补洞、重启持久化验证；兼容性上完成 1280×800 与暗色主题验证。"
     "综合判断，系统达到课程设计的验收标准。")

# ---------------------------------------------------------------- chapter 5
heading("五、总结与展望", 1)
heading("5.1 工作总结", 2)
body("本课程设计完成了一个可运行的局域网协作任务看板系统，覆盖从需求分析、方案论证、数据库设计、后端实现、"
     "前端设计到测试与部署的完整流程。系统支持加入码注册与管理员审核、管理员与成员两类角色、"
     "任务认领—提交—审核—打回闭环、评论、个人资料、审计日志与管理后台，并通过 WebSocket 实现多人实时同步。")
body("从个人收获看，主要有三点。第一，理解了“并发控制不是加锁越多越好”：本项目用行级 version 与条件 UPDATE，"
     "在保证正确性的同时避免了长事务；第二，理解了“实时系统的基础是有序”，boardSeq 与快照恢复机制让客户端可以判断消息是否丢失；"
     "第三，体会了规格与测试的价值：把字段、错误码、状态机写清楚之后，前后端可以并行开发，联调成本明显降低。")

heading("5.2 不足", 2)
body("系统仍存在一些限制。其一，会话保存在内存，服务重启后所有用户需要重新登录，且无法直接部署多个实例；"
     "其二，系统默认运行在 HTTP 上，适合内网演示，但若用于真实团队应补充 HTTPS 与更严格的会话策略；"
     "其三，审计日志目前只提供查询，没有保留期与归档策略；其四，移动端只做了响应式适配，没有专门的小屏交互优化；"
     "其五，任务附件、富文本描述等能力尚未实现。")

heading("5.3 展望", 2)
body("后续可以从三个方向改进：一是把会话与在线状态迁移到 Redis，使后端可以水平扩展，并用 Redis 发布订阅或消息队列"
     "替代单实例内存广播；二是增加任务附件、导出报表与通知中心，让系统更贴近真实项目协作；"
     "三是把状态机与权限策略配置化，支持更多角色与自定义流程。此外，可以补充 Playwright 端到端测试并接入 CI，"
     "让每次提交都自动跑完单元、集成与浏览器测试。")

# ---------------------------------------------------------------- references
heading("参考文献", 1)
refs = [
    "[1] Spring Boot Reference Documentation. VMware Tanzu, 2025.",
    "[2] Vue.js 官方文档（Vue 3）. https://cn.vuejs.org/guide/, 2025.",
    "[3] MySQL 8.4 Reference Manual. Oracle Corporation, 2025.",
    "[4] RFC 6455: The WebSocket Protocol. I. Fette, A. Melnikov. IETF, 2011.",
    "[5] Fielding R T. Architectural Styles and the Design of Network-based Software Architectures. 2000.",
    "[6] 骆昊. Java 并发编程实战（相关章节）. 北京：机械工业出版社，2020.",
    "[7] 张海藩，牟永敏. 软件工程导论（第 6 版）. 北京：清华大学出版社，2013.",
]
for ref in refs:
    p = doc.add_paragraph()
    p.paragraph_format.line_spacing = 1.5
    p.paragraph_format.left_indent = Cm(0.74)
    p.paragraph_format.first_line_indent = Cm(-0.74)
    r = p.add_run(ref)
    set_run(r, size=10.5)

# ---------------------------------------------------------------- appendix
heading("附录 A  运行说明与演示账号", 1)
body("在项目根目录执行以下命令即可启动（首次运行需先下载并初始化工具链）：")
code_block(
    """.\\scripts\\setup-tools.ps1        # 下载 JDK 21 / Maven / MySQL 到 .tools（首次）
.\\scripts\\db-init.ps1            # 初始化数据库与账号（首次）
.\\scripts\\start-all.ps1          # 启动 MySQL、后端与前端，等待健康检查
# 浏览器访问 http://127.0.0.1:5174/
.\\scripts\\stop-all.ps1           # 停止全部服务"""
)
body("健康检查地址为 http://127.0.0.1:8081/api/health。演示账号见表 A-1，加入码在 .env 中配置。")
add_table(
    ["角色", "用户名", "密码", "说明"],
    [
        ["管理员", "admin", "NB-admin-2025!", "首次启动根据环境变量创建"],
        ["成员", "zhangming", "Member@2025", "演示成员，可认领任务"],
        ["成员", "lihua", "Member@2025", "演示成员，用于审核与打回"],
        ["成员", "wangfang", "Member@2025", "演示成员"],
        ["成员", "zhaoqiang", "Member@2025", "演示成员"],
        ["成员", "chenlei", "Member@2025", "演示成员"],
        ["成员", "liuyang", "Member@2025", "演示成员"],
        ["待审核", "zhoujie", "Member@2025", "用于演示管理后台注册审核"],
    ],
    [2.4, 3.2, 4.4, 4.6],
    caption="表 A-1  演示账号",
    center_cols=[0, 1, 2],
)
body("如需恢复干净的演示数据，执行 .\\scripts\\seed-demo.ps1 -Reset；该脚本会以管理员登录，"
     "注册并审核演示成员，再通过接口写入 12 条任务（待处理 4、进行中 3、待审核 2、已完成 3）。")

body("测试命令：后端在 backend 目录执行 mvn test；前端在 frontend 目录执行 npx vitest run 与 npm run build；"
     "并发压测执行 node scripts/perf-check.mjs http://127.0.0.1:8081；广播检查执行 "
     "node scripts/ws-broadcast-check.mjs http://127.0.0.1:8081。")

update_fields_on_open()
doc.core_properties.title = "NetBoard 局域网协作任务看板系统课程报告"
doc.core_properties.author = "佘洋阳"
doc.core_properties.subject = "Java语言及网络编程课程设计"
doc.save(OUT)
print("saved:", OUT)




