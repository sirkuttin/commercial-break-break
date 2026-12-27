param(
    [Parameter(Mandatory)] [string] $Out
)
# Draws the launcher's 320x180 Android TV banner, in Commercial Break²'s style (its tools\banner.ps1)
# but told apart from CB²'s own tile: a house on the left, "Commercial Break" over a yellow
# "Launcher", and the same "CB²" badge in the bottom-right corner.
# Example: tools\banner.ps1 -Out app\src\main\res\drawable\tile_launcher.png
Add-Type -AssemblyName System.Drawing
$bmp = [System.Drawing.Bitmap]::new(320, 180)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'
$g.TextRenderingHint = 'AntiAliasGridFit'
$g.Clear([System.Drawing.ColorTranslator]::FromHtml('#101016'))
$white = [System.Drawing.Brushes]::White
$yellow = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml('#FFD400'))

# House: a roof and a body with a door cut out.
$house = [System.Drawing.Drawing2D.GraphicsPath]::new()
$house.AddPolygon([System.Drawing.PointF[]]@(
    [System.Drawing.PointF]::new(56, 34), [System.Drawing.PointF]::new(100, 72),
    [System.Drawing.PointF]::new(90, 72), [System.Drawing.PointF]::new(90, 116),
    [System.Drawing.PointF]::new(64, 116), [System.Drawing.PointF]::new(64, 94),
    [System.Drawing.PointF]::new(48, 94), [System.Drawing.PointF]::new(48, 116),
    [System.Drawing.PointF]::new(22, 116), [System.Drawing.PointF]::new(22, 72),
    [System.Drawing.PointF]::new(12, 72)))
$g.FillPath($yellow, $house)

$left = [System.Drawing.StringFormat]::new()
$left.Alignment = 'Near'
$left.LineAlignment = 'Center'
$nameFont = [System.Drawing.Font]::new('Arial Black', 26, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString("Commercial`nBreak", $nameFont, $white, [System.Drawing.RectangleF]::new(112, 10, 208, 90), $left)
$launcherFont = [System.Drawing.Font]::new('Arial Black', 25, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString('Launcher', $launcherFont, $yellow, [System.Drawing.RectangleF]::new(112, 92, 208, 34), $left)

# Badge: white rounded pill with black "CB²", as on Commercial Break²'s tiles.
$center = [System.Drawing.StringFormat]::new()
$center.Alignment = 'Center'
$center.LineAlignment = 'Center'
$badge = [System.Drawing.RectangleF]::new(236, 140, 74, 30)
$path = [System.Drawing.Drawing2D.GraphicsPath]::new()
$r = 15
$path.AddArc($badge.X, $badge.Y, 2 * $r, 2 * $r, 90, 180)
$path.AddArc($badge.Right - 2 * $r, $badge.Y, 2 * $r, 2 * $r, 270, 180)
$path.CloseFigure()
$g.FillPath($white, $path)
$badgeFont = [System.Drawing.Font]::new('Arial', 19, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString('CB²', $badgeFont, [System.Drawing.Brushes]::Black, $badge, $center)

$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
"saved $Out"
