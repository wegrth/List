package com.example.nbook.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.AlarmClock
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.CalendarCheck
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.ListTodo
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Send
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SquarePen
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X

/**
 * 全站图标唯一来源（契约 §9.3.1）：Lucide（MIT，ImageVector）。
 * 以后所有界面只从这里取图标，禁止再直接引用其它图标库。
 * 尺寸约定：顶栏/按钮 24dp、行内 20dp、勾选 CircleCheck 22dp。
 */
object NBookIcons {
    val AlarmClock: ImageVector get() = Lucide.AlarmClock
    val ArrowLeft: ImageVector get() = Lucide.ArrowLeft
    val Bell: ImageVector get() = Lucide.Bell
    val CalendarCheck: ImageVector get() = Lucide.CalendarCheck
    val CalendarDays: ImageVector get() = Lucide.CalendarDays
    val ChevronDown: ImageVector get() = Lucide.ChevronDown
    val ChevronLeft: ImageVector get() = Lucide.ChevronLeft
    val Clock: ImageVector get() = Lucide.Clock
    val Flag: ImageVector get() = Lucide.Flag
    val Info: ImageVector get() = Lucide.Info
    val Moon: ImageVector get() = Lucide.Moon
    val Repeat: ImageVector get() = Lucide.Repeat
    val Timer: ImageVector get() = Lucide.Timer
    val Trash2: ImageVector get() = Lucide.Trash2
    val CircleCheck: ImageVector get() = Lucide.CircleCheck
    val Check: ImageVector get() = Lucide.Check
    val Send: ImageVector get() = Lucide.Send
    val Mic: ImageVector get() = Lucide.Mic
    val Search: ImageVector get() = Lucide.Search
    val Settings: ImageVector get() = Lucide.Settings
    val Plus: ImageVector get() = Lucide.Plus
    val ListTodo: ImageVector get() = Lucide.ListTodo
    val ChevronRight: ImageVector get() = Lucide.ChevronRight
    val SquarePen: ImageVector get() = Lucide.SquarePen
    val Download: ImageVector get() = Lucide.Download
    val X: ImageVector get() = Lucide.X
}
