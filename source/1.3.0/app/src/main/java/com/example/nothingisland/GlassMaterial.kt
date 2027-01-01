package com.example.nothingisland

import android.graphics.*
import android.os.Build

/** No references to API 33 shader types in the legacy drawing path. */
internal interface GlassMaterial{
 fun paint(canvas:Canvas,box:RectF,radius:Float,scale:Float,x:Float,y:Float,touch:FloatArray,level:Float)
 companion object{
  fun create(image:Bitmap?):GlassMaterial?=if(Build.VERSION.SDK_INT>=33)runCatching{OpticalMaterial(image)}.getOrNull() else null
 }
}
@android.annotation.TargetApi(33)
private class OpticalMaterial(private val picture:Bitmap?):GlassMaterial{
 private val shader=RuntimeShader(SOURCE)
 private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply{this.shader=this@OpticalMaterial.shader}
 init{
  val input=if(picture!=null)BitmapShader(picture,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR).apply{
   setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
  } else ColorShaderCompat.empty()
  shader.setInputShader("art",input)
  shader.setFloatUniform("hasArt",if(picture==null)0f else 1f)
 }
 override fun paint(canvas:Canvas,box:RectF,radius:Float,scale:Float,x:Float,y:Float,touch:FloatArray,level:Float){
  shader.setFloatUniform("sizePx",box.width(),box.height())
  shader.setFloatUniform("shape",radius,scale,level)
  shader.setFloatUniform("lean",x,y)
  shader.setFloatUniform("finger",touch[0],touch[1],touch[2])
  canvas.drawRect(box,paint)
 }
 private object ColorShaderCompat{
  fun empty():Shader=LinearGradient(0f,0f,1f,1f,Color.BLACK,Color.BLACK,Shader.TileMode.CLAMP)
 }
 companion object {
  private const val SOURCE="""
uniform shader art;
uniform float hasArt;
uniform float2 sizePx;
uniform float3 shape;
uniform float2 lean;
uniform float3 finger;

half4 main(float2 p) {
 float2 halfBox = sizePx * 0.5;
 float2 pos = p - halfBox;
 float r = min(shape.x,min(halfBox.x,halfBox.y));
 float2 q = abs(pos) - halfBox + r;
 float2 outsideVec = max(q,float2(0.0));
 float dist = r - length(outsideVec) - min(max(q.x,q.y),0.0);
 float2 axis = q.x>q.y ? float2(1,0) : float2(0,1);
 float2 norm = sign(pos) * (length(outsideVec)>0.001 ? outsideVec/max(length(outsideVec),0.001) : axis);
 float d = max(0.0,dist)/shape.y;
 float bevel = min(18.0,0.22*sizePx.y/shape.y);
 float roll = 1.0-smoothstep(0.0,bevel,d);
 float2 delta = p-finger.xy;
 float spot = finger.z*exp(-dot(delta,delta)/(0.052*sizePx.y*sizePx.y));
 float2 ray = normalize(float2(-0.64,-0.78)+lean*0.45);
 float incident = dot(norm,ray);
 float spec = pow(max(0.0,incident),8.0)+0.68*pow(max(0.0,-incident),12.0);
 float fresnel = 0.035+0.965*pow(roll,4.0);
 float focus = exp(-0.48*(d-3.1)*(d-3.1));
 float light = (0.035+0.53*spec)*fresnel+focus*(0.028+0.12*spec)+0.14*spot;
 float3 rgb = float3(0.90,0.96,1.0)*light;
 float a = light;
 if(hasArt>0.5 && roll>0.001){
  float eta = 0.66667;
  float slope = 0.95*roll;
  float shift = slope*(1.0-eta*sqrt(max(0.0,1.0-slope*slope))/sqrt(1.0-eta*eta*slope*slope));
  float2 offset = (lean*4.0 - norm*(shift*bevel*1.42))*shape.y;
  float2 uv = (p+offset-spot*delta*0.23)/sizePx*float2(160,64);
  float2 spread = norm*(0.68*roll);
  float3 sampleRGB = float3(art.eval(uv+spread).r,art.eval(uv).g,art.eval(uv-spread).b);
  float band = 0.65*roll*smoothstep(0.0,0.65,p.y/sizePx.y)*shape.z;
  rgb += sampleRGB*band*(1.0-light);
  a += band*(1.0-light);
 }
 return half4(rgb,a);
}
"""
 }
}
