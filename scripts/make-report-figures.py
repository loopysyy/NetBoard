# -*- coding: utf-8 -*-
"""Generate report diagrams (architecture + task workflow) with Pillow."""
from PIL import Image, ImageDraw, ImageFont
import os

OUT = r"G:\Java课程设计\NetBoard_Java21\.tmp-report"
os.makedirs(OUT, exist_ok=True)
FONT = r"C:\Windows\Fonts\msyh.ttc"
FONT_B = r"C:\Windows\Fonts\msyhbd.ttc"


def font(size, bold=False):
    return ImageFont.truetype(FONT_B if bold else FONT, size)


def rounded(draw, box, fill, outline, width=3, r=18):
    draw.rounded_rectangle(box, radius=r, fill=fill, outline=outline, width=width)


def center_text(draw, box, text, f, fill="#1e293b", spacing=6):
    lines = text.split("\n")
    heights = []
    for ln in lines:
        b = draw.textbbox((0, 0), ln, font=f)
        heights.append(b[3] - b[1])
    total = sum(heights) + spacing * (len(lines) - 1)
    y = box[1] + (box[3] - box[1] - total) / 2
    for ln, hgt in zip(lines, heights):
        b = draw.textbbox((0, 0), ln, font=f)
        x = box[0] + (box[2] - box[0] - (b[2] - b[0])) / 2
        draw.text((x, y), ln, font=f, fill=fill)
        y += hgt + spacing


def arrow(draw, start, end, color="#475569", width=4, head=16, dash=False):
    import math

    if dash:
        # dashed line
        dx, dy = end[0] - start[0], end[1] - start[1]
        length = math.hypot(dx, dy)
        step = 18
        for i in range(0, int(length), step * 2):
            a = (start[0] + dx * i / length, start[1] + dy * i / length)
            j = min(i + step, length)
            b = (start[0] + dx * j / length, start[1] + dy * j / length)
            draw.line([a, b], fill=color, width=width)
    else:
        draw.line([start, end], fill=color, width=width)
    dx, dy = end[0] - start[0], end[1] - start[1]
    length = math.hypot(dx, dy) or 1
    ux, uy = dx / length, dy / length
    left = (end[0] - ux * head - uy * head * 0.6, end[1] - uy * head + ux * head * 0.6)
    right = (end[0] - ux * head + uy * head * 0.6, end[1] - uy * head - ux * head * 0.6)
    draw.polygon([end, left, right], fill=color)


def label(draw, xy, text, f, fill="#334155", anchor="mm"):
    draw.text(xy, text, font=f, fill=fill, anchor=anchor)


# ---------------------------------------------------------------- architecture
img = Image.new("RGB", (1600, 940), "#ffffff")
d = ImageDraw.Draw(img)
d.text((60, 40), "NetBoard 系统总体架构", font=font(40, True), fill="#0f172a")

# browser
rounded(d, (50, 150, 470, 780), "#eef2ff", "#4f46e5")
center_text(d, (50, 168, 470, 215), "浏览器端  Vue 3 + Element Plus", font(26, True), "#3730a3")
for i, t in enumerate(["登录 / 注册 / 审核状态页", "任务看板（四列 · 拖拽 · 详情）",
                       "管理后台（概览 · 审核 · 成员 · 审计）", "WebSocket 客户端（AUTH · 重连）"]):
    y = 250 + i * 110
    rounded(d, (80, y, 440, y + 78), "#ffffff", "#a5b4fc", width=2, r=12)
    center_text(d, (80, y, 440, y + 78), t, font(18), "#1e293b")

# backend
rounded(d, (610, 120, 1120, 800), "#ecfdf5", "#059669")
center_text(d, (610, 138, 1120, 185), "Spring Boot 应用（单实例）", font(26, True), "#065f46")
layers = [
    ("Web 层：REST Controller · 鉴权拦截器 · 参数校验", "#d1fae5"),
    ("Service 层：任务 / 流转 / 认证 / 评论 / 管理", "#d1fae5"),
    ("持久层：JPA Repository · 条件更新 SQL", "#d1fae5"),
    ("WebSocket：AUTH · 序号推送 · 缺口补洞", "#d1fae5"),
]
for i, (t, c) in enumerate(layers):
    y = 215 + i * 135
    rounded(d, (640, y, 1090, y + 100), c, "#34d399", width=2, r=12)
    center_text(d, (640, y, 1090, y + 100), t, font(19), "#064e3b")

# db
rounded(d, (1240, 260, 1540, 660), "#fef9c3", "#ca8a04")
center_text(d, (1240, 280, 1540, 330), "MySQL 8.4", font(28, True), "#854d0e")
center_text(d, (1240, 340, 1540, 560),
            "users\n tasks\n comments\n audit_log\n board_state", font(22), "#713f12", spacing=8)
rounded(d, (1240, 580, 1540, 645), "#ffffff", "#facc15", width=2, r=10)
center_text(d, (1240, 580, 1540, 645), "Flyway V1–V3 迁移", font(20), "#854d0e")

arrow(d, (470, 420), (610, 420), "#4f46e5")
label(d, (540, 392), "HTTP REST", font(18), "#4338ca")
label(d, (540, 462), "Bearer Token", font(18), "#4338ca")
arrow(d, (610, 610), (470, 610), "#0ea5e9", dash=True)
label(d, (540, 580), "WebSocket 事件", font(18), "#0369a1")
label(d, (540, 646), "boardSeq", font(18), "#0369a1")
arrow(d, (1120, 420), (1240, 420), "#059669")
label(d, (1180, 392), "JDBC", font(18), "#047857")

d.text((60, 840), "说明：任务写入在事务内完成，提交后才按 boardSeq 广播；会话 token 保存在内存，重启后需重新登录。",
        font=font(20), fill="#475569")
img.save(os.path.join(OUT, "fig-arch.png"))

# ------------------------------------------------------------------- workflow
img = Image.new("RGB", (1600, 620), "#ffffff")
d = ImageDraw.Draw(img)
d.text((60, 40), "任务流转：认领 — 提交审核 — 通过 / 打回", font=font(40, True), fill="#0f172a")

boxes = [
    ("待处理\nTODO", "#f1f5f9", "#94a3b8"),
    ("进行中\nDOING", "#dbeafe", "#3b82f6"),
    ("待审核\nREVIEW", "#fef3c7", "#f59e0b"),
    ("已完成\nDONE", "#dcfce7", "#22c55e"),
]
xs = [70, 460, 850, 1240]
for (t, fill, outline), x in zip(boxes, xs):
    rounded(d, (x, 210, x + 290, 360), fill, outline, width=3, r=20)
    center_text(d, (x, 210, x + 290, 360), t, font(28, True))

# create arrow into TODO
arrow(d, (20, 285), (68, 285), "#64748b")
label(d, (215, 190), "管理员创建（可不指派）", font(19, True), "#475569")

# claim
arrow(d, (360, 285), (460, 285), "#4f46e5")
label(d, (410, 190), "成员认领", font(19, True), "#4338ca")

# submit
arrow(d, (750, 285), (850, 285), "#d97706")
label(d, (800, 190), "提交审核", font(19, True), "#b45309")
label(d, (800, 400), "进度 100% 才可提交", font(17), "#d97706")

# approve
arrow(d, (1140, 285), (1240, 285), "#16a34a")
label(d, (1190, 190), "管理员通过", font(19, True), "#15803d")
label(d, (1190, 400), "放入已完成", font(17), "#16a34a")

# reject curved arrow REVIEW -> DOING
pts = [(995, 360), (995, 470), (605, 470), (605, 360)]
for a, b in zip(pts, pts[1:]):
    d.line([a, b], fill="#dc2626", width=4)
arrow(d, (605, 470), (605, 362), "#dc2626")
label(d, (800, 440), "不通过：打回（必须填写原因，写入评论）", font(20, True), "#b91c1c", anchor="mm")

d.text((60, 540), "状态只能通过 claim / submit / review 三个接口推进；成员普通 PATCH 只允许修改 progress，不能直接改 status。",
        font=font(19), fill="#475569")
img.save(os.path.join(OUT, "fig-flow.png"))
print("done")

