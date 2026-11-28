param(
    [Parameter(Mandatory)] [string] $Out,
    [Parameter(Mandatory)] [string] $Text,
    [Parameter(Mandatory)] [string] $Bg,
    [Parameter(Mandatory)] [string] $Fg,
    [int] $Size = 54
)
# Draws a 320x180 Android TV launcher banner for a service tile: the service name centered,
# with a "CB²" badge in the bottom-right corner marking it as a Commercial Break² tile.
# Example: tools\banner.ps1 -Out app\src\main\res\drawable\banner_tubi.png -Text tubi -Bg "#4A0AA8" -Fg "#FFFF13"
# The app's own tile uses two smaller lines:
#   tools\banner.ps1 -Out app\src\main\res\drawable\tile_app.png -Text "Commercial`nBreak²" -Bg "#101016" -Fg "#FFFFFF" -Size 40
Add-Type -AssemblyName System.Drawing
$bmp = [System.Drawing.Bitmap]::new(320, 180)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'
$g.TextRenderingHint = 'AntiAliasGridFit'
$g.Clear([System.Drawing.ColorTranslator]::FromHtml($Bg))

$center = [System.Drawing.StringFormat]::new()
$center.Alignment = 'Center'
$center.LineAlignment = 'Center'

$nameFont = [System.Drawing.Font]::new('Arial Black', $Size, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$nameBrush = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml($Fg))
$g.DrawString($Text, $nameFont, $nameBrush, [System.Drawing.RectangleF]::new(0, -8, 320, 180), $center)

# Badge: white rounded pill with black "CB²".
$badge = [System.Drawing.RectangleF]::new(236, 140, 74, 30)
$path = [System.Drawing.Drawing2D.GraphicsPath]::new()
$r = 15
$path.AddArc($badge.X, $badge.Y, 2 * $r, 2 * $r, 90, 180)
$path.AddArc($badge.Right - 2 * $r, $badge.Y, 2 * $r, 2 * $r, 270, 180)
$path.CloseFigure()
$g.FillPath([System.Drawing.Brushes]::White, $path)
$badgeFont = [System.Drawing.Font]::new('Arial', 19, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString('CB²', $badgeFont, [System.Drawing.Brushes]::Black, $badge, $center)

$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
"saved $Out"
