# 更新日志 · Changelog

所有面向用户的重要变更都会记录在本文件中。格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 与语义化版本规范。

## [v0.1.0] - 2026-12-31

> **上古结绳而治，今日系结记事。**  
> **结绳记（Knot It）** 首个公开发布版本正式上线 —— 一款本地优先、融合东方器物美学、将距今追踪（Last Time Tracker）与连续节律记录（Life Record）合二为一的 Android 开源应用。

### 核心亮点 / Highlights

- **本地优先 Room 架构（Local-First Room Storage）**
  - 免登录、完全离线可用，所有事件、分类与记录数据均存储在本地 SQLite / Room 数据库中，零断签焦虑、毫秒级响应。
- **宣纸与烛光双主题 + 三阶中国结 Canvas（Oriental Dual Themes & 3-Tier Knot Canvas）**
  - 内置浅色「宣纸晨光」与暖暗色「烛光夜读」双主题，搭配 12 色传统草木矿物低饱和色板。
  - 亚麻长绳时间轴与自定义 Canvas 三阶中国结：单次为**单平结**、两次为**双联结**、三次及以上为**盘长繁结**，支持二级事项向一级时间绳多彩聚合与原麻虚线「待归类结」。
- **首页可折叠迎新横幅 & 首次启动自动示例（Home Collapsing Banner & Auto Demo）**
  - 首次启动自动预置真实感东方生活示例数据，开箱即览时间绳与各类节律状态；首页顶部支持流畅折叠横幅与四类生活节律提醒（持续养成 / 周期循环 / 低频观察 / 纪念锚点）。
- **日历周 · 月 · 年三重视角 + 全部聚合视图（Calendar Week / Month / Year + All View）**
  - 支持全局周一 / 周日起始日联动，涵盖周横向直绳、月度列对齐回环蜿蜒长绳、年度真实星期偏移温润珠印矩阵及「全部」事项聚合总览。
  - 支持渐进式系结、可选起止双时间段、日历点击二次编辑，以及对称 3 秒麻线倒计时一键撤销（系结 / 解结）。
- **三款 Glance 桌面小组件：即时反馈与撤销（3 Glance Widgets with Instant Feedback & Undo）**
  - 首发内置「岁时签 (2×2)」「七日横绳 (4×1 / 4×2)」「旬月蜿蜒谱 (4×2 / 4×3)」。
  - 桌面一键快捷系结即时回显，支持防误触撤销与「待归类结」机制（下次打开首页温和提示归入二级细项）。
- **轻量化 WebP 现场照片（WebP ≤ 100 KB Photos）**
  - 单条记录支持附带最多 3 张照片，端侧自动强压缩为 WebP 格式且严格控制在 `≤ 100 KB`，兼顾清晰度与极致存储占用。
- **完整数据主权：ZIP / CSV 导入导出（ZIP / CSV Data Sovereignty）**
  - 支持一键导出完整 `ZIP` 备份包（含数据库与本地照片）及通用 `CSV` 表格，支持随时恢复与迁移。
- **可选 Supabase RLS 云端增量同步（Optional Supabase RLS Cloud Sync）**
  - 支持通过 Google 账号可选开启云端多端增量同步，全表启用 PostgreSQL Row Level Security (RLS) 隐私隔离，照片上云独立可控。

---

### English Summary

**Knot It v0.1.0** is the initial public release of our local-first Android life-rhythm & last-time tracker crafted with Oriental tactile aesthetics:

- **Local-First Room Storage**: 100% offline-capable with zero login required.
- **Oriental Dual Themes & 3-Tier Knot Canvas**: *Rice Paper Morning* & *Candlelight Reading* themes with custom Canvas knots (Single / Double / Pan-Chang) and 2-level event aggregation.
- **Home Collapsing Banner & Auto Demo**: First-launch demo seeding with collapsible banner and 4 rhythm reminder modes.
- **Calendar Week / Month / Year + All View**: Straight weekly rope, column-aligned serpentine monthly rope, true-weekday annual bead matrix, unified All view, dual start/end timestamps, and 3-second symmetric undo.
- **3 Glance Desktop Widgets**: *Season Tag (2×2)*, *7-Day Rope (4×1/4×2)*, and *Monthly Serpentine (4×2/4×3)* with instant feedback, undo, and unclassified quick-knots.
- **WebP ≤ 100 KB Photos**: On-device compression capping each photo at 100 KB (up to 3 per knot).
- **ZIP / CSV Data Sovereignty**: Full backup/restore (including photos) and portable CSV export.
- **Optional Supabase Cloud Sync**: Google Sign-In with strict PostgreSQL RLS isolation and opt-in photo sync.
