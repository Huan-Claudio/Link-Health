package br.edu.pucgoias.app.ui.comum;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.ContextCompat;
import br.edu.pucgoias.app.R;
import br.edu.pucgoias.app.data.Sessao;
import br.edu.pucgoias.app.data.remote.*;
import br.edu.pucgoias.app.model.Paciente;
import br.edu.pucgoias.app.model.Perfil;
import java.lang.ref.WeakReference;
import java.util.concurrent.CopyOnWriteArrayList;

/** Mantem o tamanho/estilo do avatar existente; foto ou bonequinho no mesmo circulo. */
public class ProfileAvatarView extends AppCompatTextView {
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
    private static Bitmap cached;
    private static String cachedKey = "", pendingKey = "";
    private static final CopyOnWriteArrayList<WeakReference<ProfileAvatarView>> views = new CopyOnWriteArrayList<>();
    private final Runnable observer = () -> post(this::refresh);
    private WeakReference<ProfileAvatarView> reference;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    public ProfileAvatarView(Context context, AttributeSet attrs) { super(context, attrs); }
    private static String key() { return Sessao.temSessaoRemota() ? Sessao.getUsuarioId() + ":" + Sessao.getImageVersion() : ""; }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); reference = new WeakReference<>(this); views.add(reference);
        Sessao.observar(observer); refresh();
    }
    @Override protected void onDetachedFromWindow() {
        Sessao.removerObservador(observer); views.remove(reference); super.onDetachedFromWindow();
    }
    private void refresh() {
        setText(Sessao.getPerfil() == Perfil.NUTRICIONISTA ? "DR" : Paciente.iniciais(Sessao.getNomeUsuario()));
        setContentDescription("Imagem de perfil de " + Sessao.getNomeUsuario());
        String current = key();
        if (!current.equals(cachedKey)) { cached = null; cachedKey = ""; }
        if (Sessao.temSessaoRemota() && Sessao.getAvatarCode().isEmpty() && !Sessao.getImageVersion().isEmpty()
                && cached == null && !current.equals(pendingKey)) {
            pendingKey = current;
            new ProfileImageApi().download(Sessao.getAccessToken(), new RecordsApi.Callback<byte[]>() {
                public void onSuccess(byte[] bytes) { MAIN.post(() -> {
                    if (!current.equals(key())) return;
                    cached = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    cachedKey = current; pendingKey = ""; redraw();
                }); }
                public void onError(String message) { MAIN.post(() -> { if (current.equals(pendingKey)) pendingKey = ""; }); }
            });
        }
        invalidate();
    }
    private static void redraw() {
        for (WeakReference<ProfileAvatarView> reference : views) {
            ProfileAvatarView view = reference.get();
            if (view != null) view.invalidate(); else views.remove(reference);
        }
    }
    @Override protected void onDraw(Canvas canvas) {
        String code = Sessao.getAvatarCode();
        float radius = Math.min(getWidth(), getHeight()) / 2f;
        if (cached != null && cachedKey.equals(key()) && code.isEmpty()) {
            setContentDescription("Foto de perfil de " + Sessao.getNomeUsuario());
            BitmapShader shader = new BitmapShader(cached, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix transform = new Matrix();
            float scale = Math.max(getWidth() / (float) cached.getWidth(), getHeight() / (float) cached.getHeight());
            transform.setScale(scale, scale); shader.setLocalMatrix(transform); paint.setShader(shader);
            canvas.drawCircle(getWidth()/2f, getHeight()/2f, radius, paint); paint.setShader(null); return;
        }
        if ("BLUE".equals(code) || "GREEN".equals(code) || "PURPLE".equals(code)) {
            setContentDescription("Avatar de perfil de " + Sessao.getNomeUsuario());
            paint.setColor(Color.parseColor("GREEN".equals(code) ? "#16805D" : "PURPLE".equals(code) ? "#7B4CC0" : "#2563EB"));
            canvas.drawCircle(getWidth()/2f, getHeight()/2f, radius, paint);
            Drawable person = ContextCompat.getDrawable(getContext(), R.drawable.ic_person);
            if (person != null) {
                person = person.mutate(); person.setTint(Color.WHITE);
                int inset = Math.round(radius * 0.4f);
                person.setBounds(inset, inset, getWidth()-inset, getHeight()-inset); person.draw(canvas);
            }
            return;
        }
        super.onDraw(canvas);
    }
}
