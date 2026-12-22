package app.nyagro.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog as M3AlertDialog
import androidx.compose.material3.DropdownMenu as M3DropdownMenu
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.theme.NyagroColors

/** The shape of a text box inside a Nyagro window. */
val NyagroFieldShape = RoundedCornerShape(16.dp)

/** Soft white text box with a thin light-blue edge that turns sky blue when typing. */
@Composable
fun nyagroFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color(0xFFF7FBFF),
    focusedBorderColor = NyagroColors.Sky600,
    unfocusedBorderColor = Color(0xFFDCE9F6),
    focusedLabelColor = NyagroColors.Sky600,
    unfocusedLabelColor = NyagroColors.Muted,
    cursorColor = NyagroColors.Sky600,
    focusedTextColor = NyagroColors.Ink,
    unfocusedTextColor = NyagroColors.Ink,
    focusedPlaceholderColor = NyagroColors.NavInactive,
    unfocusedPlaceholderColor = NyagroColors.NavInactive,
)

/**
 * Every window in the app goes through this one, so they all look the same:
 * white, very round, dark blue title, soft grey text, blue buttons.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val styledTitle: (@Composable () -> Unit)? = if (title == null) null else {
        val inner: @Composable () -> Unit = {
            ProvideTextStyle(TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 26.sp)) { title() }
        }
        inner
    }
    val styledText: (@Composable () -> Unit)? = if (text == null) null else {
        val inner: @Composable () -> Unit = {
            ProvideTextStyle(TextStyle(fontSize = 14.sp, lineHeight = 20.sp)) { text() }
        }
        inner
    }
    M3AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        title = styledTitle,
        text = styledText,
        shape = RoundedCornerShape(28.dp),
        containerColor = Color.White,
        tonalElevation = 0.dp,
        titleContentColor = NyagroColors.Ink,
        textContentColor = NyagroColors.Muted,
    )
}

/** Pop-up menus (the + button, sort, more) in the same white rounded style as the windows. */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    M3DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        containerColor = Color.White,
        tonalElevation = 0.dp,
        shadowElevation = 14.dp,
        content = content,
    )
}
