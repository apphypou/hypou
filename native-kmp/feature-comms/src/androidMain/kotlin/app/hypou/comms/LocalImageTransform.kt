package app.hypou.comms

/** Pure fit/zoom math: pan is limited by the actual fitted image, not the
 * screen rectangle. No synthetic duration or image detail is invented. */
internal data class LocalImageTransform(val scale:Float=1f,val x:Float=0f,val y:Float=0f)
internal fun localImageTransform(previous:LocalImageTransform,zoom:Float,dx:Float,dy:Float,
    focusX:Float,focusY:Float,viewW:Float,viewH:Float,imageW:Float,imageH:Float):LocalImageTransform{
    if(previous.scale !in 1f..4f || !previous.x.isFinite() || !previous.y.isFinite())return LocalImageTransform()
    if(!listOf(zoom,dx,dy,focusX,focusY,viewW,viewH,imageW,imageH).all{it.isFinite()} ||
        zoom<=0f || viewW<=0f || viewH<=0f || imageW<=0f || imageH<=0f)return previous
    val next=(previous.scale*zoom).coerceIn(1f,4f)
    val ratio=next/previous.scale
    val fitted=minOf(viewW/imageW,viewH/imageH)
    val maxX=((imageW*fitted*next-viewW)/2f).coerceAtLeast(0f)
    val maxY=((imageH*fitted*next-viewH)/2f).coerceAtLeast(0f)
    if(!maxX.isFinite() || !maxY.isFinite())return previous
    val x=if(maxX==0f)0f else ((previous.x-focusX)*ratio+focusX+dx).coerceIn(-maxX,maxX)
    val y=if(maxY==0f)0f else ((previous.y-focusY)*ratio+focusY+dy).coerceIn(-maxY,maxY)
    if(!x.isFinite() || !y.isFinite())return previous
    return LocalImageTransform(next,if(x==0f)0f else x,if(y==0f)0f else y)
}
