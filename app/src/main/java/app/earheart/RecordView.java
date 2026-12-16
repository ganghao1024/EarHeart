package app.earheart;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

final class RecordView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heart = new Path();
    private final Shader grooves = new LinearGradient(-55, -95, 55, 95,
            new int[]{0xff211c32,0xff595269,0xff171526,0xff100e1c,0xff403846,0xff151224},
            null, Shader.TileMode.CLAMP);

    RecordView(Context c) {
        super(c);
        heart.moveTo(0, 15);
        heart.cubicTo(-32, -6, -10, -22, 0, -10);
        heart.cubicTo(10, -22, 32, -6, 0, 15);
    }

    @Override protected void onDraw(Canvas c) {
        float r = getWidth() / 2f;
        c.translate(r, r);
        c.scale(r / 100, r / 100);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(grooves);
        c.drawCircle(0,0,99,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f);
        paint.setColor(0x38ffffff);
        for (int i = 40; i <= 99; i += 4) c.drawCircle(0,0,i,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffff5673);
        c.drawCircle(0,0,35,paint);
        paint.setColor(Color.WHITE);
        c.drawPath(heart,paint);
    }
}
