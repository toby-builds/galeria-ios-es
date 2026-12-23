package com.hubclub.iosgallery.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hubclub.iosgallery.data.AppSettings
import com.hubclub.iosgallery.data.SettingsStore
import com.hubclub.iosgallery.ui.theme.GalleryTheme
import kotlin.math.roundToInt

/**
 * Live appearance controls: dock size, glass transparency and theme.
 * Every change is applied immediately and remembered on the device.
 */
@Composable
fun CustomizeScreen(
    settings: AppSettings,
    onDockScale: (Float) -> Unit,
    onGlassOpacity: (Float) -> Unit,
    onThemeMode: (String) -> Unit,
    onGridColumns: (Int) -> Unit,
    onFacesEnabled: (Boolean) -> Unit,
    onFacesOnlyCharging: (Boolean) -> Unit,
    onFacesWifiOnly: (Boolean) -> Unit,
    onShowAlbum: (String) -> Unit,
    onShowAllAlbums: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    val palette = GalleryTheme.palette

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        DetailTopBar(title = "Personalizar", onBack = onBack) {
            // .glassEffect(.regular.tint(.blue.opacity(0.4)).interactive(), in: .capsule)
            GlassPanel(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .glassClickable(pressedScale = 0.92f, onClick = onReset),
                shape = RoundedCornerShape(50),
                elevation = 8.dp,
                tint = palette.accent.copy(alpha = 0.30f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Restablecer",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 28.dp)
        ) {
            // ---- live dock preview -------------------------------------------
            Text(
                text = "Vista previa",
                color = palette.secondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp)
            )
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                elevation = 14.dp,
                contentPadding = PaddingValues(vertical = 22.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.82f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    DockPill(
                        current = GalleryTab.Library,
                        onSelect = {},
                        scale = settings.dockScale
                    )
                }
            }

            // ---- álbumes ocultos ----------------------------------------------
            if (settings.hiddenAlbums.isNotEmpty()) {
                SettingsCard(
                    title = "Álbumes ocultos",
                    value = "${settings.hiddenAlbums.size}",
                    hint = "Se quitaron de la lista de Álbumes. Las fotos siguen en tu biblioteca."
                ) {
                    settings.hiddenAlbums.sorted().forEach { key ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = key.split("|").last(),
                                color = palette.primaryText,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Mostrar",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onShowAlbum(key) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Text(
                        text = "Mostrar todos",
                        color = palette.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onShowAllAlbums() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // ---- funciones inteligentes ---------------------------------------
            SettingsCard(
                title = "Funciones inteligentes",
                value = if (settings.facesEnabled) "Encendidas" else "Apagadas",
                hint = "Cada función se puede apagar por separado. Apagada, no vuelve a salir."
            ) {
                SwitchRow(
                    title = "Personas",
                    subtitle = "Agrupa las caras de tus fotos. Todo dentro del teléfono.",
                    checked = settings.facesEnabled,
                    onCheckedChange = onFacesEnabled
                )
                SwitchRow(
                    title = "Indexar solo con el cargador",
                    subtitle = "Si lo desconectas, se detiene en el acto.",
                    checked = settings.facesIndexOnlyCharging,
                    enabled = settings.facesEnabled,
                    onCheckedChange = onFacesOnlyCharging
                )
                SwitchRow(
                    title = "Bajar el modelo solo por Wi-Fi",
                    subtitle = "Con datos móviles la app te pregunta antes.",
                    checked = settings.facesWifiOnlyDownload,
                    enabled = settings.facesEnabled,
                    onCheckedChange = onFacesWifiOnly
                )
            }

            // ---- dock size ---------------------------------------------------
            SettingsCard(
                title = "Tamaño de la barra",
                value = "${(settings.dockScale * 100).roundToInt()}%",
                hint = "Haz la barra de abajo más pequeña o más grande."
            ) {
                Slider(
                    value = settings.dockScale,
                    onValueChange = onDockScale,
                    valueRange = SettingsStore.MIN_DOCK..SettingsStore.MAX_DOCK,
                    colors = sliderColors()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pequeña", color = palette.tertiaryText, fontSize = 11.sp)
                    Text("Grande", color = palette.tertiaryText, fontSize = 11.sp)
                }
            }

            // ---- glass transparency ------------------------------------------
            SettingsCard(
                title = "Transparencia de los paneles",
                value = "${(settings.glassOpacity * 100).roundToInt()}%",
                hint = "Más bajo es más transparente: tus fotos se ven a través de los paneles."
            ) {
                Slider(
                    value = settings.glassOpacity,
                    onValueChange = onGlassOpacity,
                    valueRange = SettingsStore.MIN_GLASS..1f,
                    colors = sliderColors()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Transparente", color = palette.tertiaryText, fontSize = 11.sp)
                    Text("Sólido", color = palette.tertiaryText, fontSize = 11.sp)
                }
            }

            // ---- grid columns -------------------------------------------------
            SettingsCard(
                title = "Columnas de la cuadrícula",
                value = "${settings.gridColumns} por fila",
                hint = "Cuántas miniaturas caben a lo ancho de la biblioteca."
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (2..5).forEach { count ->
                        ThemeChip(
                            label = "$count",
                            selected = settings.gridColumns == count,
                            modifier = Modifier.weight(1f),
                            onClick = { onGridColumns(count) }
                        )
                    }
                }
            }

            // ---- theme --------------------------------------------------------
            SettingsCard(
                title = "Apariencia",
                value = when (settings.themeMode) {
                    "light" -> "Claro"
                    "dark" -> "Oscuro"
                    else -> "Sistema"
                },
                hint = "Sigue al sistema, o quédate en claro u oscuro."
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro")
                        .forEach { (key, label) ->
                            ThemeChip(
                                label = label,
                                selected = settings.themeMode == key,
                                modifier = Modifier.weight(1f),
                                onClick = { onThemeMode(key) }
                            )
                        }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = GalleryIcons.Shield,
                    contentDescription = null,
                    tint = palette.tertiaryText,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "Guardado solo en este dispositivo: sin cuenta, sin sincronización.",
                    color = palette.tertiaryText,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = GalleryTheme.palette.accent,
    activeTrackColor = GalleryTheme.palette.accent,
    inactiveTrackColor = GalleryTheme.palette.accent.copy(alpha = 0.18f)
)

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = GalleryTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) palette.primaryText else palette.tertiaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = palette.secondaryText,
                fontSize = 12.sp
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    value: String,
    hint: String,
    content: @Composable () -> Unit
) {
    val palette = GalleryTheme.palette
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(24.dp),
        elevation = 14.dp,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = palette.primaryText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = value,
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = hint,
                color = palette.secondaryText,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ThemeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = GalleryTheme.palette
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (selected) palette.accent.copy(alpha = 0.20f)
                else palette.groupedBackground
            )
            .glassClickable(pressedScale = 0.94f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.secondaryText,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}
