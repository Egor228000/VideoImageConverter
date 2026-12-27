package org.example.project

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import videoimageconverter.composeapp.generated.resources.*
import java.awt.Cursor
import java.io.File

@Composable
fun App(appViewModel: AppViewModel, dialogSettings: FileKitDialogSettings) {
    val listImage by appViewModel.listImage.collectAsStateWithLifecycle()
    val listVideo by appViewModel.listVideo.collectAsStateWithLifecycle()
    val statuses by appViewModel.conversionStatuses.collectAsStateWithLifecycle()
    val progress by appViewModel.progress.collectAsStateWithLifecycle()
    val isConverting by appViewModel.isConverting.collectAsStateWithLifecycle()
    val savedFolder by appViewModel.selectedFolder.collectAsStateWithLifecycle()
    val selectedFolder = savedFolder?.path.orEmpty()

    val imageFormats = remember { listOf("png", "jpg", "webp") }
    val videoFormats = remember { listOf("mp4", "avi", "mov", "gif") }
    var expandedImage by remember { mutableStateOf(false) }
    var expandedVideo by remember { mutableStateOf(false) }
    var selectedFormatImage by rememberSaveable { mutableStateOf("jpg") }
    var selectedFormatVideo by rememberSaveable { mutableStateOf("mp4") }
    var pickerError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val hasFiles = listImage.isNotEmpty() || listVideo.isNotEmpty()

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
    ) {
        RowIconText(
            resourceText = Res.string.source_files,
            resourceIcon = Res.drawable.folder,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.25f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FileDropZone(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                fileType = FileType.Image,
                onFileDropped = appViewModel::addImage,
                selectedFiles = listImage,
                textType = Res.string.image_text,
                textDescription = Res.string.image_type,
                iconType = Res.drawable.photo_alt,
            )
            FileDropZone(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                fileType = FileType.Video,
                onFileDropped = appViewModel::addVideo,
                selectedFiles = listVideo,
                textType = Res.string.video_text,
                textDescription = Res.string.video_type,
                iconType = Res.drawable.movie,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
            ) {
                RowIconText(
                    resourceText = Res.string.conversion_settings,
                    resourceIcon = Res.drawable.settings,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        FormatsList(
                            expanded = expandedImage,
                            onExpandedChange = { expandedImage = it },
                            listFormats = imageFormats,
                            selectedFormat = selectedFormatImage,
                            onFormatSelected = { selectedFormatImage = it },
                            resourceText = Res.string.image_format,
                            resourceIcon = Res.drawable.photo_alt,
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        FormatsList(
                            expanded = expandedVideo,
                            onExpandedChange = { expandedVideo = it },
                            listFormats = videoFormats,
                            selectedFormat = selectedFormatVideo,
                            onFormatSelected = { selectedFormatVideo = it },
                            resourceText = Res.string.Video_format,
                            resourceIcon = Res.drawable.video,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                RowIconText(
                    resourceText = Res.string.folder_to_save,
                    resourceIcon = Res.drawable.folder_open,
                    iconSize = 18.dp,
                    fontSize = 14.sp,
                )

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = selectedFolder,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(Res.string.folder_placeholder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                pickerError = null
                                scope.launch {
                                    try {
                                        val folder = appViewModel.openFolderPicker(dialogSettings)
                                        if (folder != null) {
                                            appViewModel.saveFolder(folder.absolutePath)
                                        }
                                    } catch (e: Exception) {
                                        pickerError = e.message ?: e.javaClass.simpleName
                                    }
                                }
                            },
                            enabled = !isConverting,
                            modifier = Modifier.pointerHoverIcon(
                                PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
                            ),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.folder_open),
                                contentDescription = stringResource(Res.string.choose_folder),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    shape = RoundedCornerShape(10.dp),
                )

                pickerError?.let { error ->
                    Text(
                        text = "${stringResource(Res.string.picker_error)}: $error",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(0.3f)) {
                        CustomButton(
                            text = stringResource(Res.string.clear),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            icon = Res.drawable.trash,
                            onClick = { appViewModel.clearList() },
                            enabled = !isConverting && hasFiles,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Box(modifier = Modifier.weight(0.7f)) {
                        CustomButton(
                            text = if (isConverting) {
                                stringResource(Res.string.converting)
                            } else {
                                stringResource(Res.string.convert)
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = Res.drawable.bolt,
                            onClick = {
                                scope.launch {
                                    appViewModel.convertAll(
                                        outputDir = File(selectedFolder),
                                        imageFormat = selectedFormatImage,
                                        videoFormat = selectedFormatVideo,
                                    )
                                }
                            },
                            enabled = !isConverting && hasFiles && selectedFolder.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.25f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                RowIconText(
                    resourceText = Res.string.process,
                    resourceIcon = Res.drawable.hourglasshigh,
                    iconSize = 18.dp,
                    fontSize = 14.sp,
                )

                Spacer(Modifier.height(10.dp))

                val animatedProgress by animateFloatAsState(
                    targetValue = progress.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 250),
                    label = "conversion-progress",
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )

                Spacer(Modifier.height(12.dp))

                if (statuses.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.progress_idle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                } else {
                    val statusScroll = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(statusScroll)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            statuses.forEach { status ->
                                StatusRow(status)
                            }
                        }
                        VerticalScrollbar(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight(),
                            adapter = rememberScrollbarAdapter(statusScroll),
                            style = ScrollbarStyle(
                                minimalHeight = 16.dp,
                                thickness = 8.dp,
                                shape = RoundedCornerShape(8.dp),
                                hoverDurationMillis = 200,
                                unhoverColor = MaterialTheme.colorScheme.outlineVariant,
                                hoverColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(status: ConversionStatus) {
    val (label, tint) = when (status.state) {
        ConversionState.Pending -> stringResource(Res.string.status_pending) to MaterialTheme.colorScheme.onSurfaceVariant
        ConversionState.Converting -> stringResource(Res.string.status_converting) to MaterialTheme.colorScheme.primary
        ConversionState.Success -> stringResource(Res.string.status_success) to MaterialTheme.colorScheme.tertiary
        ConversionState.Failed -> stringResource(Res.string.status_failed) to MaterialTheme.colorScheme.error
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = status.fileName,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val message = if (status.state == ConversionState.Failed && !status.message.isNullOrBlank()) {
            "$label: ${status.message}"
        } else {
            label
        }
        Text(
            text = message,
            color = tint,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CustomButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: DrawableResource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.38f),
            disabledContentColor = contentColor.copy(alpha = 0.6f),
        ),
        border = BorderStroke(1.dp, contentColor.copy(alpha = if (enabled) 0.25f else 0.12f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            tint = contentColor.copy(alpha = if (enabled) 1f else 0.6f),
            modifier = Modifier.size(20.dp),
            contentDescription = null,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatsList(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    listFormats: List<String>,
    selectedFormat: String,
    onFormatSelected: (String) -> Unit,
    resourceText: StringResource,
    resourceIcon: DrawableResource,
) {
    Column {
        RowIconText(
            resourceText = resourceText,
            resourceIcon = resourceIcon,
            iconSize = 18.dp,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = selectedFormat,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                shape = RoundedCornerShape(10.dp),
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
            ) {
                listFormats.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(option, color = MaterialTheme.colorScheme.onSurface)
                        },
                        onClick = {
                            onFormatSelected(option)
                            onExpandedChange(false)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun RowIconText(
    resourceText: StringResource,
    resourceIcon: DrawableResource,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    fontSize: TextUnit = 17.sp,
    colorText: Color = MaterialTheme.colorScheme.onBackground,
    colorIcon: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(resourceIcon),
            tint = colorIcon,
            modifier = Modifier.size(iconSize),
            contentDescription = null,
        )
        Text(
            text = stringResource(resourceText),
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            color = colorText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
