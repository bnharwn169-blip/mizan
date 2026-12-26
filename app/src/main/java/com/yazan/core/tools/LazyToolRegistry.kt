package com.yazan.core.tools

import com.yazan.core.routing.YazanTaskType

data class YazanToolDescriptor(
    val id: String,
    val titleAr: String,
    val description: String,
    val categories: Set<YazanTaskType>,
    val keywords: Set<String>,
)

/**
 * Lazy Tool Loading registry: only injects the relevant subset of tools per command
 * instead of dumping 40+ schemas into every prompt (faster, lower RAM & tokens).
 */
object LazyToolRegistry {
    val allTools: List<YazanToolDescriptor> = listOf(
        YazanToolDescriptor(
            id = "android_intent",
            titleAr = "فتح مباشر (Intents)",
            description = "Open apps, URLs, share sheets, alarms, or settings directly without UI clicking.",
            categories = setOf(YazanTaskType.QUICK, YazanTaskType.VISION),
            keywords = setOf("افتح", "شغل", "رابط", "منبه", "إعدادات", "open", "launch", "intent"),
        ),
        YazanToolDescriptor(
            id = "wireless_adb_shell",
            titleAr = "أوامر النظام (ADB uid 2000)",
            description = "Run shell commands, install APKs, manage permissions, and run maintenance tasks.",
            categories = setOf(YazanTaskType.CODING, YazanTaskType.QUICK),
            keywords = setOf("adb", "shell", "ثبّت", "تثبيت", "أمر", "صلاحية", "apk", "pm", "صيانة"),
        ),
        YazanToolDescriptor(
            id = "screen_vision_touch",
            titleAr = "رؤية الشاشة واللمس",
            description = "Read Accessibility tree or compressed WebP screenshot (password-redacted) and tap/type/swipe.",
            categories = setOf(YazanTaskType.VISION, YazanTaskType.QUICK),
            keywords = setOf("شاشة", "اضغط", "اكتب", "فيديو", "لعبة", "powerpoint", "capcut", "tap", "screen"),
        ),
        YazanToolDescriptor(
            id = "clipboard_read_write",
            titleAr = "الحافظة",
            description = "Read or update Android clipboard content on command.",
            categories = setOf(YazanTaskType.QUICK, YazanTaskType.CODING, YazanTaskType.RESEARCH),
            keywords = setOf("منسوخ", "حافظة", "نسخ", "لصق", "clipboard", "paste", "copy"),
        ),
        YazanToolDescriptor(
            id = "book_pdf_reader",
            titleAr = "قارئ الكتب والـ PDF",
            description = "Read PDF/EPUB/TXT/DOCX aloud in background or auto-turn pages via OCR.",
            categories = setOf(YazanTaskType.RESEARCH, YazanTaskType.QUICK),
            keywords = setOf("كتاب", "اقرأ", "pdf", "epub", "ملزمة", "صفحة", "read", "book"),
        ),
        YazanToolDescriptor(
            id = "dubbing_engine",
            titleAr = "الدبلجة العربية",
            description = "Synced buffered video dubbing player or offline file dubbing (ffmpeg+whisper+TTS).",
            categories = setOf(YazanTaskType.AUDIO_STT, YazanTaskType.QUICK),
            keywords = setOf("دبلج", "دبلجة", "ترجم", "مسلسل", "حلقة", "فيديو", "dub", "video"),
        ),
        YazanToolDescriptor(
            id = "maintenance_tools",
            titleAr = "الصيانة الخفيفة",
            description = "Trim caches, inspect crash logcat, dumpsys battery/meminfo, and AppOps privacy checks.",
            categories = setOf(YazanTaskType.QUICK, YazanTaskType.CODING),
            keywords = setOf("صيانة", "كاش", "انهيار", "بطارية", "رام", "تنظيف", "cache", "logcat", "crash"),
        ),
        YazanToolDescriptor(
            id = "ubuntu_workspace",
            titleAr = "بيئة الأكواد (Ubuntu)",
            description = "Execute Python/Node/Go/Shell code inside the optional on-demand Ubuntu pack.",
            categories = setOf(YazanTaskType.CODING),
            keywords = setOf("كود", "مشروع", "موقع", "python", "node", "git", "go", "script", "code"),
        ),
        YazanToolDescriptor(
            id = "image_generator",
            titleAr = "توليد الصور",
            description = "Generate images, logos, or icons via the best configured image model.",
            categories = setOf(YazanTaskType.IMAGE_GEN),
            keywords = setOf("صورة", "ارسم", "شعار", "أيقونة", "image", "logo", "draw"),
        ),
        YazanToolDescriptor(
            id = "skill_recorder",
            titleAr = "تسجيل مهارة (Skill)",
            description = "Save reusable automation workflows keyed by Accessibility Resource ID.",
            categories = setOf(YazanTaskType.VISION, YazanTaskType.CODING),
            keywords = setOf("مهارة", "احفظ", "روتين", "كرر", "skill", "workflow", "macro"),
        ),
    )

    fun selectRelevant(prompt: String, taskType: YazanTaskType, maxTools: Int = 4): List<YazanToolDescriptor> {
        val lower = prompt.lowercase()
        return allTools
            .map { tool ->
                var score = 0
                if (taskType in tool.categories) score += 2
                score += tool.keywords.count { lower.contains(it) } * 3
                tool to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(maxTools)
            .map { it.first }
            .ifEmpty { allTools.take(3) }
    }
}
