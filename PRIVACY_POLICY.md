# 结绳记（Knot It）隐私政策与免责声明 / Privacy Policy & Disclaimer

**生效日期 / Effective Date**：2026-12-31  
**应用名称 / App Name**：结绳记（Knot It）  
**开源仓库 / Repository**：https://github.com/CookieLau/knotit

---

## 第一部分：隐私政策（中文版）

感谢您使用开源免费应用**「结绳记（Knot It）」**。我们高度重视您的个人隐私与数据主权。本政策旨在清晰、透明地说明本应用如何处理您的数据。

### 1. 本地优先原则（Local-First by Default）
- **免登录离线可用**：您无需注册或登录任何账号，即可在手机本地完整使用事件管理、打结记录、图文备注、日历视图、桌面小组件及本地导入导出功能。
- **纯本地存储**：在未开启云同步的情况下，您的所有记录与压缩图片仅存储在您设备的应用专属私有沙盒目录中，开发者及任何第三方均无法访问。

### 2. 我们收集与处理的数据（仅在您主动开启 Google 云同步时）
当且仅当您主动点击「使用 Google 登录开启云同步」时，我们会处理以下最小必要数据以提供跨设备备份与同步服务：
1. **基础身份标识**：通过 Google 官方授权（Google Sign-In / Credential Manager）获取您的 **Google 用户唯一标识符（UID）**、**电子邮箱地址**及默认显示昵称（仅用于云端数据归属识别与界面欢迎语展示）。
2. **结绳记录数据**：您主动创建的事件分类、打结时间、日历日期及文字说明。
3. **可选的压缩图片数据**：若您使用「图文记录」且在设置中保持开启「同步图文记录中的压缩照片」，照片将在您的手机端本地压缩为 WebP 格式（`<= 100 KB`）后上传至专属私有云存储空间；您可随时在「我的 - 设置」中关闭照片上云开关。

### 3. 数据存储与安全隔离
- 云同步后端托管于 **Supabase** 云基础设施，全程通过 HTTPS/TLS 加密传输。
- 数据库与文件存储均强制启用 **PostgreSQL 行级安全策略（Row Level Security, RLS）**，从数据库底层强制隔离，确保仅有您本人的登录凭证可读写归属于您的数据。
- **绝不商业化变现**：本应用为免费开源项目，**不包含任何第三方广告 SDK、行为追踪统计 SDK，绝不出售、出租或向任何第三方共享您的个人数据。**

### 4. 您对数据的完全控制权（导出、退出与彻底删除）
- **随时导出**：您可在应用内随时将全部记录与照片导出为标准本地 `ZIP` 备份包或 `CSV` 表格文件。
- **随时停止同步**：您可随时登出账号或关闭照片云同步。
- **永久删除权（Right to Erasure）**：您可在应用内「我的 - 账号设置」中点击**「永久删除云端数据并注销」**，系统将立即不可逆地清空云端数据库及存储桶中与您账号关联的所有记录、图片及账户信息。您也可通过 GitHub Issues 联系开发者协助处理。

### 5. 设备权限说明
- **通知权限（可选）**：仅用于发送您主动开启的持续习惯断签提醒或周期事项到期提醒。
- **相机 / 系统照片选择器（可选）**：仅在您使用「图文记录」时按需调用，不后台静默读取您的相册。
- **网络权限**：仅在您主动登录 Google 账号并进行云端同步时使用。

---

## 第二部分：重要免责声明（Disclaimer）

1. **非医疗器械与非诊疗建议声明**  
   尽管「结绳记（Knot It）」可用于记录个人日常身体状况（如皮肤过敏、感冒等发生时间、部位说明与留影），但**本应用仅作为一般性个人日常笔记工具，并非医疗器械，亦不具备任何医疗监测、诊断、预防或治疗功能**。应用内的任何统计信息或提醒均不构成医学建议。如有健康不适，请务必及时前往正规医疗机构就诊并遵医嘱。
2. **「按现状（AS-IS）」免费服务与数据备份声明**  
   本应用及其配套的可选免费云同步服务完全基于开源共享精神**免费、“按现状（AS-IS）”且“按可用性（AS-AVAILABLE）”提供**，不附带任何明示或暗示的可用性保证（包括但不限于服务不中断、免费云实例休眠维护、系统省电策略导致的提醒延迟或数据不丢失担保）。**强烈建议您定期使用应用内置的「导出完整备份（ZIP）」功能在本地妥善备份重要个人数据**。在适用法律允许的最大范围内，开发者不对因使用或无法使用本应用所产生的任何直接或间接损失承担赔偿责任。

---

## Part 3: Privacy Policy & Disclaimer (English Summary for Google OAuth Verification)

**Knot It (结绳记)** is a free, open-source (GPL-3.0), local-first personal tracking Android application.

1. **Data Collection & Usage**:
   - **Offline / Local-First**: All core features work completely offline without signing in. Data stays exclusively on the user's device unless cloud sync is explicitly enabled.
   - **Optional Google Sign-In & Cloud Sync**: When a user voluntarily signs in with Google, we authenticate via Google ID Token with **Supabase Auth** and store only the user's basic account identifier (UID, email, display name), user-created event logs, and (if enabled by the user) client-side compressed WebP attachment images (`<= 100 KB`) for the sole purpose of cross-device synchronization.
2. **Data Protection & Zero Sharing**:
   - All network traffic is encrypted via TLS/HTTPS. Database tables and private storage buckets enforce strict **Row Level Security (RLS)** (`auth.uid() = user_id`).
   - We embed **zero advertising SDKs and zero third-party analytics trackers**. We **never** sell, rent, or share user data with any third parties.
3. **Data Retention, Export & Account Deletion**:
   - Users can export all data (`ZIP` / `CSV`) locally at any time.
   - Users can permanently and immediately delete their account and all synced cloud records/photos directly inside the app via **Profile & Settings → Delete Cloud Account & Data**.
4. **Medical & Warranty Disclaimer**:
   - Knot It is strictly a personal lifestyle logging utility and **not a medical device**. It provides no medical advice or diagnosis.
   - Provided free of charge **"AS IS"** under the **GNU GPL v3.0** license without warranty of any kind. Users are encouraged to keep regular local backups via the built-in export tool.
