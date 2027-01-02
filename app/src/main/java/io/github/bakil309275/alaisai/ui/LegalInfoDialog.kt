package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.alaisaiDialogSafePadding
import io.github.bakil309275.alaisai.core.design.util.tr

enum class LegalTab(val label: String) {
    PRIVACY("🔒 سياسة الخصوصية"),
    TERMS("📄 الشروط والأحكام"),
    DELETE_ACCOUNT("🗑 حذف الحساب"),
}

private data class LegalSection(
    val title: String,
    val body: String,
    val danger: Boolean = false,
)

private val PRIVACY_SECTIONS = listOf(
    LegalSection(
        title = "الخلاصة",
        body = "العيسائي برو يعمل على جهازك، ولا يجمع أي بيانات تلقائياً في الوضع الافتراضي، ولا يستخدم أدوات تحليل أو إعلانات خارجية أو تتبعاً. عند تفعيل الخدمات الاختيارية (منصة المجتمع والمحفظة والإشعارات ونحوها) تُرسَل إلى خادمنا البيانات الموصوفة أدناه فقط، وبحسب ما تستعمله بنفسك.",
    ),
    LegalSection(
        title = "البيانات المخزّنة على جهازك",
        body = "التطبيقات والملاحظات والإضافات وإعداداتك تُحفظ داخل التخزين المحلي في جهازك. كلمات المرور تُخزَّن مجزّأة (hashed) ولا تُحفظ نصاً صريحاً. رموز الاتصال (GitHub PAT وAlaisai Cloud ورموز الجلسة) تُحفظ مشفّرة عبر Android Keystore وGoogle Tink. يمكنك حذف كل شيء في أي وقت بإزالة التطبيق أو إعادة ضبط المصنع.",
    ),
    LegalSection(
        title = "الخدمات الاختيارية على خادمنا",
        body = "معرّف جهاز عشوائي ورقم إصدار التطبيق لعدّ الأجهزة النشطة (يُحذف بعد 400 يوم من عدم النشاط)، وتفاعلاتك على المنشورات، ورسائلك للمالك (تُحذف بعد 180 يوماً).",
    ),
    LegalSection(
        title = "حساب المنصة والمنشورات والمحفظة",
        body = "إن أنشأت حساباً نخزّن اسمك المعروض، وبريدك أو رقم هاتفك، وكلمة مرورك مجزّأة، ومنشوراتك وتعليقاتك وملفاتك ومجموعاتك ورسائلك الخاصة (تُحذف المحادثات الخاصة تلقائياً بعد 90 يوماً). عند استعمال المحفظة نسجّل الرصيد وسجل الحركات ومشتريات الإضافات ومستحقات الصنّاع وطلبات السحب لتشغيل المحفظة ومنع الاحتيال فقط.",
    ),
    LegalSection(
        title = "حماية الحساب والأجهزة والإشعارات (FCM)",
        body = "لحماية حسابك نربطه بمعرّف عشوائي لجهازك، ونطلب تحققاً عند الدخول من جهاز جديد (بريد، جهاز موثوق، أو اعتماد المالك). يستعمل تطبيق أندرويد خدمة Firebase Cloud Messaging من Google لإيصال الإشعارات فقط، ولا نستعمل Firebase للتحليلات أو الإعلانات.",
    ),
    LegalSection(
        title = "المزامنة مع GitHub وسحابة العيسائي",
        body = "عند تفعيل المزامنة تنتقل ملفاتك مباشرة من جهازك إلى المستودع أو الخدمة السحابية التي تحددها أنت (GitHub أو سحابة العيسائي أو WebDAV)، مع إمكانية التشفير بعبارة لا نعرفها ولا نخزّنها. لا نبيع بياناتك ولا نشاركها مع معلنين.",
    ),
    LegalSection(
        title = "مساعد كلود وفحص الفيديو والإشراف",
        body = "نصوص أسئلتك لمساعد كلود تُحفظ لتحسين الإرشاد ومراجعة الطلبات المخالفة (لا تكتب فيها كلمات مرور). قد يُفحص الفيديو المرفوع للتحقق من خلوّه من شعارات المنصات الأخرى. ويمكن الإبلاغ عن أي مخالفة بزر 🚩.",
    ),
    LegalSection(
        title = "مدد الاحتفاظ والأطفال وحقوقك",
        body = "المحادثات الخاصة: 90 يوماً. رسائل المالك: 180 يوماً. معرّفات الأجهزة غير النشطة: 400 يوماً. بلاغات الأمان المغلقة: 60 يوماً. التطبيق غير موجّه للأطفال دون 13 عاماً. يمكنك تعديل بياناتك أو حذف حسابك في أي وقت من داخل التطبيق أو عبر التواصل مع المالك.",
    ),
)

private val TERMS_SECTIONS = listOf(
    LegalSection(
        title = "الاستخدام",
        body = "العيسائي برو أداة مجانية تُقدَّم «كما هي». أنت مسؤول عن المحتوى الذي تضيفه من تطبيقات وإضافات وملاحظات، وعن الالتزام بالأنظمة المعمول بها.",
    ),
    LegalSection(
        title = "المحتوى في منصة المجتمع",
        body = "يُمنع نشر ما يخالف الأنظمة أو يتضمن إساءة أو تحرشاً أو كراهية أو عنفاً أو محتوى جنسياً أو انتحال شخصية أو برمجيات خبيثة أو انتهاكاً لحقوق الآخرين. نحتفظ بحق حذف أي محتوى وتجميد الحساب أو حظره عند المخالفة.",
    ),
    LegalSection(
        title = "فيديوهات ومحتوى المنصات الأخرى",
        body = "يُمنع رفع أو نشر فيديوهات أو صور منزَّلة من تيك توك أو إنستغرام أو يوتيوب أو سناب شات أو غيرها، أو التي تحمل شعاراً أو علامة مائية لمنصة أخرى، أو أي محتوى لا تملك حقوق نشره.",
    ),
    LegalSection(
        title = "الحساب والمحفظة والنقاط",
        body = "النقاط وحدات استعمال داخل التطبيق وليست عملة ولا وديعة بنكية، ولا تُستبدل بنقد إلا ما تقرره المنصة صراحةً لمستحقات صنّاع المحتوى. حذف الحساب نهائي ولا يُسترد رصيده.",
    ),
    LegalSection(
        title = "الإضافات والنسخ الاحتياطي وإخلاء المسؤولية",
        body = "لا تثبّت إضافات من مصدر لا تثق به. احتفظ بنسخة احتياطية وبعبارة التشفير لأن البيانات المحلية لا يمكن استرجاعها دونها. قد تُحدَّث هذه الشروط ويظهر تاريخ آخر تحديث داخل الصفحة.",
    ),
)

private val DELETE_ACCOUNT_SECTIONS = listOf(
    LegalSection(
        title = "الطريقة الأسرع: من داخل التطبيق",
        body = "1) افتح منصة المجتمع وسجّل الدخول.\n2) اذهب إلى حسابك ← تعديل الملف الشخصي.\n3) اضغط بطاقة «🗑 حذف الحساب» ثم «حذف حسابي نهائياً».\n4) أدخل كلمة مرورك للتأكيد، فيُحذف حسابك فوراً.",
    ),
    LegalSection(
        title = "ماذا يُحذف فوراً؟",
        body = "• حسابك وبياناته الشخصية (الاسم، البريد أو الهاتف، كلمة المرور المجزّأة).\n• منشوراتك وتعليقاتك وملفاتك ومجموعاتك وصداقاتك ومتابعاتك ورسائلك الخاصة.\n• أجهزتك المسجّلة ورموز الإشعارات.\n• محفظتك ورصيدك ومخزون هداياك وما تملكه من إضافات ومستحقاتك وبيانات وكالتك وإعلاناتك. لا يُسترد الرصيد بعد الحذف.",
        danger = true,
    ),
    LegalSection(
        title = "ماذا قد يبقى؟",
        body = "• سجل الحركات المالية للمحاسبة ومنع الاحتيال دون أي اسم أو بريد أو هاتف (معرّف رقمي مجرّد فقط)، ويُفرَّغ منه رقم حساب الاستلام.\n• سجلات الأمن والإشراف مدة محدودة (حتى 60 يوماً بعد إغلاقها) ثم تُحذف.",
    ),
    LegalSection(
        title = "لا تستطيع الدخول إلى حسابك؟",
        body = "اطلب الحذف عبر «تواصل مع المالك» داخل التطبيق أو عبر GitHub Issues بعنوان «طلب حذف حساب» مع ذكر اسم حسابك أو معرّفه فقط. لا تكتب كلمة المرور أبداً.",
    ),
    LegalSection(
        title = "بيانات جهازك المحلية",
        body = "ملاحظاتك وتطبيقاتك وإعداداتك مخزّنة على جهازك فقط. تُحذف من «لوحة الإدارة ← النظام ← إعادة ضبط المصنع» أو بإزالة التطبيق.",
    ),
)

/**
 * Reusable in-app legal screen content matching `privacy.html`, `terms.html`,
 * and `delete-account.html` (`v2.33.0` Google Play compliance).
 */
@Composable
fun LegalInfoContent(
    initialTab: LegalTab = LegalTab.PRIVACY,
    signedIn: Boolean = false,
    onRequestDeleteAccount: (() -> Unit)? = null,
    onContactOwner: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val tabListState = rememberLazyListState()
    LaunchedEffect(activeTab) {
        val idx = LegalTab.entries.indexOf(activeTab)
        if (idx >= 0) tabListState.animateScrollToItem(idx)
    }
    val sections = when (activeTab) {
        LegalTab.PRIVACY -> PRIVACY_SECTIONS
        LegalTab.TERMS -> TERMS_SECTIONS
        LegalTab.DELETE_ACCOUNT -> DELETE_ACCOUNT_SECTIONS
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = tr("🔒 الخصوصية والشروط وحذف الحساب"),
            onClose = onClose,
        )

        LazyRow(
            state = tabListState,
            modifier = Modifier.testTag("legal_tabs"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LegalTab.entries) { tab ->
                val selected = tab == activeTab
                val isDangerTab = tab == LegalTab.DELETE_ACCOUNT
                Surface(
                    color = when {
                        selected && isDangerTab -> g.dangerBtn
                        selected -> g.accent
                        else -> g.glass
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        when {
                            selected && isDangerTab -> g.dangerBtn
                            selected -> g.accent
                            isDangerTab -> g.dangerBtn.copy(alpha = 0.6f)
                            else -> g.border
                        },
                    ),
                    modifier = Modifier.clickable { activeTab = tab },
                ) {
                    Text(
                        text = tr(tab.label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            selected && isDangerTab -> g.toolbarInk
                            selected -> g.accentInk
                            isDangerTab -> g.danger
                            else -> g.text
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = g.border)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("legal_body"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tr(
                            when (activeTab) {
                                LegalTab.PRIVACY -> "سياسة الخصوصية"
                                LegalTab.TERMS -> "الشروط والأحكام"
                                LegalTab.DELETE_ACCOUNT -> "حذف الحساب والبيانات"
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (activeTab == LegalTab.DELETE_ACCOUNT) g.danger else g.text,
                    )
                    Text(
                        text = "${tr("آخر تحديث")}: 2026-12-21 · io.github.bakil309275.alaisai",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                }
            }

            items(sections) { sec ->
                AlaisaiPanel(
                    borderColor = if (sec.danger) g.dangerBtn.copy(alpha = 0.75f) else null,
                    contentPadding = 12.dp,
                ) {
                    Text(
                        text = tr(sec.title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (sec.danger) g.danger else g.accent,
                    )
                    Text(
                        text = tr(sec.body),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                }
            }

            if (activeTab == LegalTab.DELETE_ACCOUNT) {
                item {
                    AlaisaiPanel(
                        modifier = Modifier.testTag("legal_actions_panel"),
                        borderColor = g.dangerBtn.copy(alpha = 0.7f),
                        contentPadding = 12.dp,
                    ) {
                        if (signedIn && onRequestDeleteAccount != null) {
                            AlaisaiPillButton(
                                text = tr("🗑 حذف حسابي نهائياً"),
                                onClick = onRequestDeleteAccount,
                                containerColor = g.dangerBtn,
                                contentColor = g.toolbarInk,
                                borderColor = g.dangerBtn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("legal_delete_account_btn"),
                            )
                        } else {
                            Text(
                                text = tr("سجّل الدخول إلى حسابك لحذفه فوراً، أو أرسل طلب حذف للمالك دون إرسال كلمة المرور."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        }
                        if (onContactOwner != null) {
                            AlaisaiPillButton(
                                text = tr("✉️ تواصل مع المالك"),
                                onClick = onContactOwner,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("legal_contact_owner_btn"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LegalInfoDialog(
    initialTab: LegalTab = LegalTab.PRIVACY,
    signedIn: Boolean = false,
    onRequestDeleteAccount: (() -> Unit)? = null,
    onContactOwner: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.panel)
                .alaisaiDialogSafePadding(),
        ) {
            LegalInfoContent(
                initialTab = initialTab,
                signedIn = signedIn,
                onRequestDeleteAccount = onRequestDeleteAccount,
                onContactOwner = onContactOwner,
                onClose = onDismiss,
            )
        }
    }
}
