package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

private fun progress(value: Float): Float {
    val f = value.coerceIn(0f, 1f)
    return f * f * (3 - 2 * f)
}

// Orthographic projection of the Blender layout. Each building grows from its footprint.
// Back-to-front order allows the arcades to occlude people and the nearer streets to hide the far ones.
internal fun Modifier.makkahCity(camera: HaramPanorama, sky: ValleySky, heightPx: Int, orbit: State<Float>) =
    drawWithCache {
        val h = if (heightPx > 0) heightPx.toFloat() else size.height
        val w = size.width
        val unit = min(w / 390f, h / 500f)
        val timeline = camera.timeline
        val day = sky.daylight
        fun tone(n: Long, d: Long) = lerp(Color(n), Color(d), day)
        val earth = tone(0xFF364053, 0xFFD7B082)
        val sand = tone(0xFF656075, 0xFFF1D4A6)
        val dark = tone(0xFF10172C, 0xFF553727)
        val trim = Color(0xFFF0BC5A)
        val slate = tone(0xFF41516D, 0xFF748084)
        val glow = tone(0xFFFFCC73, 0xFF4D3225)
        val terrain = Brush.verticalGradient(
            0f to earth.copy(alpha=0f), .26f to earth, .6f to sand, 1f to dark,
            startY = h * .38f, endY = h * .94f,
        )
        val ridges = List(3) { layer ->
            Path().apply {
                moveTo(-w, h)
                for (i in -80..160) {
                    val x = i / 80f
                    val z = .485f + .04f * layer + .047f * cos((x-.5f)*6f) +
                        .023f*sin(i*.27f + layer*3f) + .012f*cos(i*.83f) + .006f*sin(i*7.7f)
                    lineTo(w*x, z*h)
                }
                lineTo(w*2, h)
                close()
            }
        }
        val haze = Brush.verticalGradient(
            listOf(earth.copy(alpha=0f), earth), h*.43f, h*.59f,
        )
        val path = Path()
        fun DrawScope.quad(a: Offset,b: Offset,c: Offset,d: Offset,color: Color) {
            path.reset()
            path.moveTo(a.x,a.y); path.lineTo(b.x,b.y); path.lineTo(c.x,c.y); path.lineTo(d.x,d.y)
            path.close()
            drawPath(path,color)
        }
        val brown = List(5) { lerp(earth,sand,it/5f) }
        val shadow = dark.copy(alpha=.38f)
        val buildings = timeline.buildings.toMutableList()
        onDrawBehind {
            val t = timeline.seconds
            val turn = orbit.value + .09f + t*.006f
            val angle = turn * PI.toFloat()*2
            val co = cos(angle)
            val si = sin(angle)
            val elevation = .47f + camera.tilt*.97f + progress((t-7)/4)*.19f
            val up = sin(elevation)
            val forward = cos(elevation)
            val scale = unit * (4.9f - 2.08f*progress((t-6)/6) + .38f*progress((t-14)/5))
            val center = Offset(w*.5f,h*.63f)
            fun project(x: Float,y: Float,z: Float=0f) =
                center + Offset(co*x-si*y, -(si*x+co*y)*up-z*forward) * scale
            drawRect(terrain, Offset(0f,h*.38f), Size(w,h*.62f))
            ridges.forEachIndexed { i, ridge ->
                translate(left = w*.11f*sin(angle)*(i+1)) {
                    drawPath(ridge,lerp(earth,dark,.22f+i*.14f))
                    drawPath(ridge,haze)
                }
            }
            val court = progress((t-7)/3)
            if (court>0) {
                val r = 36f*court
                quad(project(-r,-r),project(-r,r),project(r,r),project(r,-r),sand)
            }
            val people = (progress((t-2)/4)*35 + court*105).toInt()
            for (i in 0 until people) {
                val a = i*2.4f+t*.36f
                val r = 13f + (i*7%19)*.64f
                val foot = project(cos(a)*r,sin(a)*r)
                drawLine(if (i%4==0) dark else Color(0xFFF4EAD1),foot,
                    foot-Offset(0f,scale*1.3f*forward), scale*.55f, StrokeCap.Round)
            }
            buildings.sortByDescending { it.x*si + it.y*co }
            for (b in buildings) {
                val base = project(b.x,b.y)
                // Fade distant housing into the hills without cutting through the sanctuary.
                val visibility = if (b.kind == 'H') progress((base.y / h - .465f) / .055f) else 1f
                val grown = progress((t-b.birth)/1.8f) * visibility
                if (grown<=0) continue
                if (base.x !in -42f*unit..w+42f*unit || base.y > h*.96f) continue
                val kaaba = b.kind=='K'
                val arcade = b.kind=='A'
                val minaret = b.kind=='T'
                val roof = b.height*grown
                val rise = Offset(0f, -roof*scale*forward)
                val dx = (project(b.width*.5f,0f)-center)*if(si>=0) 1f else -1f
                val dy = (project(0f,b.depth*.5f)-center)*if(co>=0) 1f else -1f
                val near = base-dx-dy
                val sideA = base+dx-dy
                val sideB = base-dx+dy
                val far = base+dx+dy
                val cast = Offset(scale*roof*.56f,scale*roof*.13f)
                quad(sideA,near,near+cast,sideA+cast,shadow)
                quad(sideB,near,near+cast,sideB+cast,shadow)
                val cloth = progress((t-4)/1.2f)
                val wall = if (kaaba) lerp(dark,Color(0xFF131419),cloth) else brown[b.shade]
                for (face in 0..1) {
                    val end = if (face==0) sideA else sideB
                    val shade = if(face==0) .19f else .46f
                    val surface = if (kaaba) lerp(wall,Color.Black,shade) else lerp(wall,dark,shade)
                    quad(near,end,end+rise,near+rise,surface)
                    val edge = end-near
                    if (abs(edge.x)<unit) continue
                    if (kaaba) {
                        val gold = trim.copy(alpha=cloth)
                        quad(near+rise*.72f,end+rise*.72f,end+rise*.81f,near+rise*.81f,gold)
                        for (course in 1..9) {
                            val start = near+rise*(course/10f)
                            drawLine(sand.copy(alpha=.23f*(1-cloth)),start,start+edge,.68f*unit)
                        }
                        if (face==0) {
                            val door = near+edge*.21f+rise*.1f
                            quad(door,door+edge*.18f,door+edge*.18f+rise*.39f,door+rise*.39f,gold)
                        }
                    } else if (arcade) {
                        path.reset()
                        fun at(x:Float,y:Float) = near+edge*x+rise*y
                        val a=at(.12f,0f);val c=at(.12f,.51f);val e=at(.88f,.51f);val f=at(.88f,0f)
                        val peak=at(.5f,1.12f)
                        path.moveTo(a.x,a.y);path.lineTo(c.x,c.y)
                        path.quadraticTo(peak.x,peak.y,e.x,e.y)
                        path.lineTo(f.x,f.y);path.close()
                        drawPath(path,dark)
                        drawLine(sand,near+rise*.88f,end+rise*.88f,unit)
                    } else if (!minaret && abs(edge.x)>unit*5) {
                        for (j in 1..2) {
                            val start = near+edge*(.32f*j)+rise*.44f
                            quad(start,start+edge*.13f,start+edge*.13f+rise*.26f,start+rise*.26f,glow)
                        }
                    }
                }
                quad(near+rise,sideA+rise,far+rise,sideB+rise,if (kaaba) lerp(earth,Color(0xFF252229),cloth) else wall)
                if (arcade || minaret) {
                    val radius = scale*b.width*.43f*(if (arcade) progress((t-13.8f)/1.8f) else grown)
                    if (radius>0) {
                        val cap=base+rise
                        drawCircle(slate,radius,cap)
                        drawCircle(sand.copy(alpha=.45f),radius*.57f,cap-Offset(radius*.28f,radius*.31f))
                        if (minaret) {
                            drawLine(trim,cap,cap+rise*.2f,unit)
                            for (j in 1..2) {
                                val ledge=base+rise*(.38f*j)
                                drawOval(sand,ledge-Offset(radius*1.8f,radius*.55f),Size(radius*3.6f,radius*1.1f))
                            }
                        }
                    }
                }
            }
        }
    }
