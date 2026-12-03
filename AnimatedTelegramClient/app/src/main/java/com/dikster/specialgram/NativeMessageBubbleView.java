package com.dikster.specialgram;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.Layout;
import android.text.style.AlignmentSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.List;

/** Native Java rendering for a single chat message bubble. */
public final class NativeMessageBubbleView extends LinearLayout {
    public interface Listener {
        void onLongPress(View anchor);
        void onReaction(String emoji);
        default void onDownloadMedia() { }
    }

    private TgMessage message;
    private Listener listener;
    private int textColor, mutedColor, accentColor, incomingColor, outgoingColor, panelColor;
    private float radius;
    private Bitmap bitmap;
    private VideoView video;
    private NativeShapeVideoView shapeVideo;
    private NativeGifView gifView;
    private NativeTgsStickerView tgsStickerView;
    private NativeWebmStickerView webmStickerView;
    private boolean hasBeenAttached;
    private ImageView mediaImage;
    private String mediaImagePath="";
    private TextView plainTextBody;
    private LinearLayout bubbleContainer;
    private List<String> photoGalleryPaths=java.util.Collections.emptyList();
    private int photoGalleryIndex;
    private static final ExecutorService MESSAGE_IMAGE_LOADER=Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER=new Handler(Looper.getMainLooper());

    public NativeMessageBubbleView(Context context, TgMessage message, int textColor,
                                   int mutedColor, int accentColor, int incomingColor,
                                   int outgoingColor, int panelColor, float radius,
                                   boolean groupedPrevious, boolean groupedNext, Listener listener) {
        super(context);
        update(message, textColor, mutedColor, accentColor, incomingColor, outgoingColor,
                panelColor, radius, groupedPrevious, groupedNext, listener);
    }

    public void update(TgMessage value, int text, int muted, int accent, int incoming,
                       int outgoing, int panel, float bubbleRadius, boolean groupedPrevious,
                       boolean groupedNext, Listener callback) {
        this.listener = callback;
        boolean visualStyleChanged = textColor != text || mutedColor != muted || accentColor != accent
                || incomingColor != incoming || outgoingColor != outgoing || panelColor != panel
                || radius != bubbleRadius || groupedPrevious != previousGrouped
                || groupedNext != nextGrouped;
        boolean changed = message == null || !message.equals(value) || visualStyleChanged;
        this.textColor = text; this.mutedColor = muted; this.accentColor = accent;
        this.incomingColor = incoming; this.outgoingColor = outgoing;
        this.panelColor = panel; this.radius = bubbleRadius;
        this.previousGrouped = groupedPrevious; this.nextGrouped = groupedNext;
        if (changed) {
            if (!visualStyleChanged && isPlainTextOnlyChange(message,value)
                    && plainTextBody != null && bubbleContainer != null) {
                message=value;
                plainTextBody.setText(buildTextWithFooter(value));
                bubbleContainer.setContentDescription((value.getOutgoing()?"Ваше сообщение: ":"Сообщение: ")
                        + (empty(value.getText())?"Медиафайл":value.getText()) + ". Удерживайте для выделения");
            } else {
                this.message = value;
                render();
            }
        }
    }

    public void setPhotoGallery(List<String> paths,int currentIndex) {
        if(paths==null||paths.isEmpty()){
            photoGalleryPaths=java.util.Collections.emptyList();
            photoGalleryIndex=0;
            return;
        }
        // The list is an immutable snapshot owned by NativeMessageListView;
        // share it instead of copying the same gallery for every recycled row.
        photoGalleryPaths=paths;
        photoGalleryIndex=Math.max(0,Math.min(currentIndex,photoGalleryPaths.size()-1));
    }

    private boolean previousGrouped, nextGrouped;

    private boolean isPlainTextOnlyChange(TgMessage oldValue,TgMessage newValue){
        if(oldValue==null||newValue==null||oldValue.getText().equals(newValue.getText()))return false;
        return oldValue.getId()==newValue.getId()
                &&oldValue.getSenderId()==newValue.getSenderId()
                &&oldValue.isOutgoing()==newValue.isOutgoing()
                &&oldValue.getDate()==newValue.getDate()
                &&oldValue.isRead()==newValue.isRead()
                &&oldValue.getReplyToMessageId()==newValue.getReplyToMessageId()
                &&oldValue.getReplyToText().equals(newValue.getReplyToText())
                &&oldValue.getReactions().equals(newValue.getReactions())
                &&oldValue.getVideoShape().equals(newValue.getVideoShape())
                &&oldValue.getVideoPath().equals(newValue.getVideoPath())
                &&oldValue.getPhotoPath().equals(newValue.getPhotoPath())
                &&oldValue.getMediaKind().equals(newValue.getMediaKind())
                &&oldValue.getMediaPath().equals(newValue.getMediaPath())
                &&oldValue.getMediaName().equals(newValue.getMediaName())
                &&oldValue.getMediaMimeType().equals(newValue.getMediaMimeType())
                &&oldValue.getMediaDuration()==newValue.getMediaDuration()
                &&oldValue.getMediaSize()==newValue.getMediaSize()
                &&oldValue.isPinned()==newValue.isPinned()
                &&java.util.Arrays.equals(oldValue.getMediaWaveform(),newValue.getMediaWaveform())
                &&empty(oldValue.getMediaKind())&&empty(newValue.getMediaKind())
                &&empty(oldValue.getPhotoPath())&&empty(newValue.getPhotoPath())
                &&empty(oldValue.getVideoPath())&&empty(newValue.getVideoPath());
    }

    private void render() {
        stopMedia();
        plainTextBody=null;
        bubbleContainer=null;
        removeAllViews();
        setOrientation(HORIZONTAL);
        setGravity(message.getOutgoing() ? Gravity.END : Gravity.START);
        LinearLayout bubble = new LinearLayout(getContext());
        bubbleContainer=bubble;
        bubble.setOrientation(VERTICAL);
        boolean videoNoteMessage="videoNote".equals(message.getMediaKind());
        boolean stickerMessage="sticker".equals(message.getMediaKind());
        // Media messages use a nearly transparent, tight capsule; the media itself
        // stays visually dominant and any caption is laid out beneath it.
        boolean photoMessage="photo".equals(message.getMediaKind())&&!empty(message.getPhotoPath());
        boolean regularVideoMessage="video".equals(message.getMediaKind())&&!empty(message.getVideoPath())
                ||(!empty(message.getVideoPath())&&!videoNoteMessage);
        boolean mediaMessage=photoMessage||regularVideoMessage;
        int mediaPadding=mediaMessage?dp(3):0;
        bubble.setPadding(videoNoteMessage||stickerMessage?0:mediaMessage?mediaPadding:dp(10),
                videoNoteMessage||stickerMessage?0:mediaMessage?mediaPadding:dp(6),
                videoNoteMessage||stickerMessage?0:mediaMessage?mediaPadding:dp(10),
                videoNoteMessage||stickerMessage?0:mediaMessage?mediaPadding:dp(6));
        float r = dp(Math.max(radius, 18f));
        float join = dp(Math.max(8f, Math.min(11f, radius * 0.62f)));
        float topLeft = !message.getOutgoing() && previousGrouped ? join : r;
        float topRight = message.getOutgoing() && previousGrouped ? join : r;
        float bottomLeft = !message.getOutgoing() && nextGrouped ? join : r;
        float bottomRight = message.getOutgoing() && nextGrouped ? join : r;
        GradientDrawable shape;
        if (videoNoteMessage || stickerMessage) {
            shape = new GradientDrawable(); shape.setColor(Color.TRANSPARENT);
        } else if(mediaMessage){
            shape = new GradientDrawable();
            shape.setColor(withAlpha(message.getOutgoing()?outgoingColor:incomingColor,0.12f));
        } else if (message.getOutgoing()) {
            shape = outgoingGradient(outgoingColor);
        } else {
            shape = new GradientDrawable(); shape.setColor(incomingColor);
        }
        shape.setCornerRadii(new float[]{topLeft,topLeft,topRight,topRight,
                bottomRight,bottomRight,bottomLeft,bottomLeft});
        bubble.setBackground(shape);
        bubble.setFocusable(true);
        bubble.setContentDescription((message.getOutgoing()?"Ваше сообщение: ":"Сообщение: ")
                + (empty(message.getText())?"Медиафайл":message.getText()) + ". Удерживайте для выделения");
        bindMessageLongPress(bubble);

        if (message.getReplyToMessageId() != 0L) {
            LinearLayout replyRow = new LinearLayout(getContext());
            replyRow.setOrientation(HORIZONTAL);
            replyRow.setGravity(Gravity.CENTER_VERTICAL);
            View replyAccent = new View(getContext());
            GradientDrawable replyAccentShape = new GradientDrawable();
            replyAccentShape.setColor(accentColor);
            replyAccentShape.setCornerRadius(dp(2));
            replyAccent.setBackground(replyAccentShape);
            replyRow.addView(replyAccent, new LayoutParams(dp(2), dp(30)));
            TextView reply = text(empty(message.getReplyToText())
                    ? "Сообщение" : message.getReplyToText(), accentColor, 12, false);
            reply.setMaxLines(2);
            reply.setMaxWidth(Math.min(dp(260),
                    Math.round(getResources().getDisplayMetrics().widthPixels * 0.62f)));
            reply.setEllipsize(android.text.TextUtils.TruncateAt.END);
            reply.setPadding(dp(7), dp(2), 0, dp(2));
            replyRow.addView(reply, new LayoutParams(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT));
            LayoutParams replyParams = new LayoutParams(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT);
            replyParams.bottomMargin = dp(5);
            bubble.addView(replyRow, replyParams);
        }

        String kind = safe(message.getMediaKind());
        if (!safe(message.getPhotoPath()).isEmpty() && "photo".equals(kind)) {
            addImage(bubble, message.getPhotoPath(), mediaMaxWidthDp(), 420, true);
            if (!empty(message.getText()) && !"📷 Фото".equals(message.getText()))
                bubble.addView(text(message.getText(), textColor, 15, false));
        } else if ("sticker".equals(kind)) {
            if (!empty(message.getMediaPath())) {
                String stickerPath=message.getMediaPath();
                String stickerMime=safe(message.getMediaMimeType()).toLowerCase(Locale.US);
                if (stickerMime.startsWith("video/webm")
                        || stickerPath.toLowerCase(Locale.US).endsWith(".webm")) {
                    webmStickerView = new NativeWebmStickerView(getContext(), stickerPath);
                    bindMessageLongPress(webmStickerView);
                    bubble.addView(webmStickerView, new LayoutParams(dp(190), dp(190)));
                } else if (stickerMime.startsWith("video/")
                        || stickerPath.toLowerCase(Locale.US).endsWith(".mp4")) {
                    addVideo(stickerBubbleContainer(bubble), stickerPath, false);
                } else if ("application/x-tgsticker".equals(stickerMime)
                        ||stickerPath.toLowerCase(Locale.US).endsWith(".tgs")){
                    tgsStickerView=new NativeTgsStickerView(getContext(),stickerPath);
                    bindMessageLongPress(tgsStickerView);
                    bubble.addView(tgsStickerView,new LayoutParams(dp(190),dp(190)));
                }else addImage(bubble,stickerPath,156,156,false);
            } else bubble.addView(text("Стикер загружается…", mutedColor, 13, false));
        } else if ("contact".equals(kind)) {
            addContact(bubble);
        } else if ("location".equals(kind)) {
            addLocation(bubble);
        } else if ("document".equals(kind)) {
            addDocument(bubble);
            if (!empty(message.getText()) && !message.getText().startsWith("📎"))
                bubble.addView(text(message.getText(), textColor, 14, false));
        } else if ("audio".equals(kind) || "voice".equals(kind)) {
            boolean voiceNote = "voice".equals(kind);
            NativeAudioMessagePlayerView player = new NativeAudioMessagePlayerView(getContext(),
                    message.getMediaPath(), empty(message.getMediaName()) ? message.getText() : message.getMediaName(),
                    message.getMediaDuration(), textColor, mutedColor, accentColor,
                    message.getMediaWaveform(), voiceNote);
            player.setOnMessageLongClickListener(v -> {
                if (listener != null) listener.onLongPress(NativeMessageBubbleView.this);
                return true;
            });
            int playerWidth = voiceNote ? dp(player.getPreferredBubbleWidthDp()) : LayoutParams.WRAP_CONTENT;
            bubble.addView(player, new LayoutParams(playerWidth, LayoutParams.WRAP_CONTENT));
        } else if ("animation".equals(kind) && !empty(message.getMediaPath())) {
            String animationPath=message.getMediaPath();
            if(animationPath.toLowerCase(Locale.US).endsWith(".gif")
                    ||"image/gif".equalsIgnoreCase(message.getMediaMimeType())){
                gifView=new NativeGifView(getContext(),animationPath);
                bindMessageLongPress(gifView);
                if(gifView.isPlayable())bubble.addView(gifView,new LayoutParams(dp(230),dp(230)));
                else bubble.addView(text("Не удалось воспроизвести GIF",mutedColor,13,false));
            }else addVideo(bubble,animationPath,false);
            if (!empty(message.getText()) && !"GIF".equals(message.getText()))
                bubble.addView(text(message.getText(), textColor, 14, false));
        } else if ("animation".equals(kind)) {
            bubble.addView(text("GIF загружается…",mutedColor,13,false));
        } else if ("videoNote".equals(kind)) {
            addVideo(bubble,message.getVideoPath(),true);
        } else if ("video".equals(kind)) {
            addVideo(bubble,message.getVideoPath(),false);
            if(!empty(message.getText())&&!"🎥 Видео".equals(message.getText()))
                bubble.addView(text(message.getText(),textColor,15,false));
        } else if (!empty(message.getVideoPath())) {
            // A generic video attachment must never inherit the circular video-note
            // renderer. Only TDLib MessageVideoNote uses the custom video-note shape.
            addVideo(bubble, message.getVideoPath(), false);
            if (!empty(message.getText()) && !"🎥 Видео".equals(message.getText()))
                bubble.addView(text(message.getText(), textColor, 12, false));
        } else {
            TextView body = text("", textColor, 16, false);
            body.setText(buildTextWithFooter(message));
            body.setLineSpacing(dp(2), 1f);
            plainTextBody=body;
            bubble.addView(body);
        }

        LinearLayout footer = new LinearLayout(getContext());
        footer.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        TextView time = text(formatTime(message.getDate()), mutedColor, 11, false);
        footer.addView(time);
        if (message.getOutgoing())
            footer.addView(text(message.isRead() ? "  ✓✓" : "  ✓",
                    message.isRead() ? accentColor : mutedColor, 11, false));
        if (message.isPinned())
            footer.addView(text("📌 ", mutedColor, 10, false), 0);
        // Plain-text messages render time and read state inline with the final line;
        // media bubbles retain a separate compact metadata row.
        if (plainTextBody == null) {
            LayoutParams footerParams = new LayoutParams(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT);
            footerParams.topMargin = dp(2);
            bubble.addView(footer, footerParams);
        }

        if (message.getReactions() != null && !message.getReactions().isEmpty()) {
            LinearLayout reactions = new LinearLayout(getContext());
            reactions.setOrientation(HORIZONTAL);
            reactions.setPadding(0, dp(5), 0, 0);
            for (TgReaction reaction : message.getReactions()) {
                TextView chip = text(reaction.getEmoji() + " " + reaction.getCount(),
                        reaction.getChosen() ? accentColor : textColor, 12, true);
                chip.setPadding(dp(8), dp(4), dp(8), dp(4));
                GradientDrawable chipBg = new GradientDrawable();
                chipBg.setColor(reaction.getChosen() ? withAlpha(accentColor, 0.28f)
                        : withAlpha(panelColor, 0.80f));
                chipBg.setCornerRadius(dp(30));
                chip.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,
                        reaction.getChosen()?withAlpha(accentColor,0.28f):withAlpha(panelColor,0.80f),30f));
                chip.setFocusable(true);chip.setClickable(true);
                chip.setContentDescription("Реакция "+reaction.getEmoji()+", "+reaction.getCount());
                chip.setOnClickListener(v -> { if (listener != null) listener.onReaction(reaction.getEmoji()); });
                bindMessageLongPress(chip);
                LayoutParams cp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                cp.rightMargin = dp(5);
                reactions.addView(chip, cp);
            }
            HorizontalScrollView reactionScroll = new HorizontalScrollView(getContext());
            reactionScroll.setHorizontalScrollBarEnabled(false);
            reactionScroll.addView(reactions, new HorizontalScrollView.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            bubble.addView(reactionScroll);
        }
        addView(bubble, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    private GradientDrawable outgoingGradient(int color) {
        int[] colors;
        switch (color) {
            case 0xFF3390EC: colors = new int[]{0xFF45A5F5, 0xFF3390EC, 0xFF287CCB}; break;
            case 0xFF657D98: colors = new int[]{0xFF91A4BA, 0xFF657D98, 0xFF485D75}; break;
            case 0xFFB36B42: colors = new int[]{0xFFFFB36B, 0xFFE98B55, 0xFFB85A45}; break;
            case 0xFF347F9C: colors = new int[]{0xFF63C6D9, 0xFF348FAF, 0xFF326A9D}; break;
            case 0xFF568B68: colors = new int[]{0xFF8DCB8C, 0xFF4F9B75, 0xFF39775E}; break;
            case 0xFF9A75B8: colors = new int[]{0xFFC5A1E8, 0xFF9875C9, 0xFF7659A8}; break;
            case 0xFFB85F86: colors = new int[]{0xFFFFA0BC, 0xFFD66C9D, 0xFFAD4D87}; break;
            case 0xFF397F72: colors = new int[]{0xFF78D8B8, 0xFF3D9D91, 0xFF32716D}; break;
            case 0xFF7C4F9F: colors = new int[]{0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF007AFF, 0xFFAF52DE}; break;
            default: colors = new int[]{blend(color, Color.WHITE, .16f), color, blend(color, Color.BLACK, .12f)}; break;
        }
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
    }
    private int blend(int from, int to, float amount) {
        return Color.rgb(Math.round(Color.red(from)*(1f-amount)+Color.red(to)*amount),
                Math.round(Color.green(from)*(1f-amount)+Color.green(to)*amount),
                Math.round(Color.blue(from)*(1f-amount)+Color.blue(to)*amount));
    }

    private void addLocation(LinearLayout parent){
        String coordinates=safe(message.getMediaPath());
        String[] parts=coordinates.split(",",2);
        double latitude,longitude;
        try{
            if(parts.length!=2)throw new NumberFormatException("missing coordinates");
            latitude=Double.parseDouble(parts[0]);
            longitude=Double.parseDouble(parts[1]);
            if(!Double.isFinite(latitude)||!Double.isFinite(longitude)
                    ||latitude < -90d||latitude > 90d||longitude < -180d||longitude > 180d)
                throw new NumberFormatException("coordinates out of range");
        }catch(Exception invalid){
            parent.addView(text("Геопозиция недоступна",mutedColor,13,false));
            return;
        }
        LinearLayout card=new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setPadding(dp(12),dp(10),dp(12),dp(10));
        card.setMinimumWidth(dp(220));
        card.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,
                withAlpha(accentColor,0.12f),12f));
        TextView pin=text("⌖",accentColor,28,true);
        pin.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(pin);
        boolean live="live".equals(message.getMediaName());
        card.addView(text(live?"Геопозиция в реальном времени":"Местоположение",textColor,14,true));
        card.addView(text(String.format(Locale.US,"%.5f, %.5f",latitude,longitude),
                mutedColor,11,false));
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription("Открыть местоположение на карте");
        card.setOnClickListener(v->{
            try{
                Uri map=Uri.parse("geo:"+latitude+","+longitude+"?q="+latitude+","+longitude);
                getContext().startActivity(new Intent(Intent.ACTION_VIEW,map));
            }catch(Exception ignored){}
        });
        bindMessageLongPress(card);
        parent.addView(card);
    }

    private void addContact(LinearLayout parent){
        LinearLayout card=new LinearLayout(getContext());
        card.setOrientation(HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(8),dp(8),dp(10),dp(8));
        card.setMinimumWidth(dp(220));card.setMinimumHeight(dp(64));
        card.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,12f));
        TextView avatar=text("♙",Color.WHITE,25,true);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable avatarBg=new GradientDrawable();
        avatarBg.setColor(accentColor);avatarBg.setShape(GradientDrawable.OVAL);
        avatar.setBackground(avatarBg);
        card.addView(avatar,new LayoutParams(dp(46),dp(46)));
        LinearLayout labels=new LinearLayout(getContext());labels.setOrientation(VERTICAL);
        LayoutParams labelParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        labelParams.leftMargin=dp(10);
        labels.addView(text(empty(message.getMediaName())?"Контакт":message.getMediaName(),
                textColor,14,true));
        String[] parts=message.getText().split("\\n",2);
        String phone=parts.length>1?parts[1].trim():"";
        labels.addView(text(phone.isEmpty()?"Номер не указан":phone,mutedColor,12,false));
        card.addView(labels,labelParams);
        TextView call=text("☎",accentColor,20,true);
        call.setGravity(Gravity.CENTER);
        card.addView(call,new LayoutParams(dp(38),dp(42)));
        if(!phone.isEmpty()){
            card.setContentDescription("Позвонить контакту "+message.getMediaName()+", "+phone);
            card.setOnClickListener(v->{
                try{
                    Intent intent=new Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+Uri.encode(phone)));
                    getContext().startActivity(intent);
                }catch(Exception ignored){}
            });
        }
        bindMessageLongPress(card);
        parent.addView(card);
    }

    private void addDocument(LinearLayout parent) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(6), dp(8), dp(6));
        row.setMinimumHeight(dp(48));
        row.setFocusable(true);row.setClickable(true);
        row.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,10f));
        row.setContentDescription("Открыть файл "+(empty(message.getMediaName())?"":message.getMediaName()));
        row.setOnClickListener(v -> MediaPreparation.openDownloadedMedia(getContext(),
                message.getMediaPath(), message.getMediaMimeType()));
        bindMessageLongPress(row);
        NativeActionGlyphView icon = new NativeActionGlyphView(getContext(),
                NativeActionGlyphView.DOCUMENT,textColor);
        row.addView(icon,new LayoutParams(dp(32),dp(36)));
        LinearLayout labels = new LinearLayout(getContext());
        labels.setOrientation(VERTICAL);
        LayoutParams labelParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = dp(10);
        labels.addView(text(empty(message.getMediaName()) ? "Файл" : message.getMediaName(), textColor, 14, false));
        String state = empty(message.getMediaPath()) ? "Загрузка…" : "Открыть файл";
        labels.addView(text(MediaPreparation.formatFileSize(message.getMediaSize()) + " · " + state,
                mutedColor, 11, false));
        row.addView(labels, labelParams);
        parent.addView(row);
    }

    private LinearLayout stickerBubbleContainer(LinearLayout bubble){
        LinearLayout holder=new LinearLayout(getContext());
        holder.setOrientation(LinearLayout.VERTICAL);
        bubble.addView(holder,new LayoutParams(dp(180),dp(180)));
        return holder;
    }

    private int mediaMaxWidthDp(){
        int screenWidth=getResources().getDisplayMetrics().widthPixels;
        float density=getResources().getDisplayMetrics().density;
        return Math.max(1,Math.min(Math.round(screenWidth*0.78f/density),520));
    }

    private void addImage(LinearLayout parent, String path, int width, int maxHeight, boolean open) {
        ImageView image = new ImageView(getContext());
        mediaImage=image;
        mediaImagePath=path;
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setAdjustViewBounds(true);
        image.setMaxHeight(dp(maxHeight));
        image.setMaxWidth(dp(width));
        // Stickers are transparent artwork, not photos: never paint a placeholder tile
        // behind their alpha channel.
        image.setBackground(open
                ? roundBackground(withAlpha(mutedColor,0.12f),12)
                : new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        image.setClipToOutline(true);
        image.setContentDescription(open?"Открыть фотографию":"Медиафайл");
        if (open) {
            image.setFocusable(true);
            image.setClickable(true);
            image.setOnClickListener(v -> MediaPreparation.openDownloadedMedia(getContext(),
                empty(message.getMediaPath()) ? path : message.getMediaPath(), "image/*",
                photoGalleryPaths, photoGalleryIndex));
        }
        bindMessageLongPress(image);
        parent.addView(image, new LayoutParams(dp(width), LayoutParams.WRAP_CONTENT));
        final int targetWidth=dp(width)*2,targetHeight=dp(maxHeight)*2;
        MESSAGE_IMAGE_LOADER.execute(()->{
            Bitmap decoded=null;
            try{decoded=decodeSampledBitmap(path,targetWidth,targetHeight);}
            catch(RuntimeException ignored){decoded=null;}
            final Bitmap result=decoded;
            MAIN_HANDLER.post(()->{
                if(mediaImage==image&&path.equals(mediaImagePath)){
                    if(result!=null&&!result.isRecycled()){
                        bitmap=result;
                        image.setImageBitmap(result);
                    }else{
                        image.setContentDescription("Не удалось загрузить изображение");
                        if(open) image.setBackground(roundBackground(withAlpha(mutedColor,0.22f),12));
                    }
                }else if(result!=null&&!result.isRecycled())result.recycle();
            });
        });
    }

    private Bitmap decodeSampledBitmap(String path,int targetWidth,int targetHeight) {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(path,bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        int sample=1;
        int targetLongestSide=Math.max(targetWidth,targetHeight);
        int sourceLongestSide=Math.max(bounds.outWidth,bounds.outHeight);
        while(sourceLongestSide/(sample*2)>=targetLongestSide)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        return BitmapFactory.decodeFile(path,options);
    }

    private void addVideo(LinearLayout parent, String path, boolean customShape) {
        if (customShape) {
            shapeVideo = new NativeShapeVideoView(getContext(), path, message.getVideoShape());
            shapeVideo.setContentDescription(empty(path)
                    ?"Видеокружок загружается"
                    :"Видеокружок. Нажмите, чтобы приостановить или продолжить");
            shapeVideo.setOnDownloadClickListener(()->{
                if(listener!=null)listener.onDownloadMedia();
                shapeVideo.setDownloading(true);
            });
            shapeVideo.setOnClickListener(v->{
                if(shapeVideo.isDownloaded())shapeVideo.togglePlayback();
                else shapeVideo.performDownloadClick();
            });
            // Long press on a video note opens the same message action sheet as text/media.
            // Playback sound remains controlled by the player's on-screen controls.
            shapeVideo.setOnMessageLongClickListener(v->{
                if(listener!=null)listener.onLongPress(NativeMessageBubbleView.this);
                return true;
            });
            parent.addView(shapeVideo, new LayoutParams(dp(224), dp(224)));
        } else {
            shapeVideo=new NativeShapeVideoView(getContext(),path,"rect");
            shapeVideo.setOnOptionsClickListener(()->{
                if(listener!=null)listener.onLongPress(NativeMessageBubbleView.this);
            });
            shapeVideo.setOnDownloadClickListener(()->{
                if(listener!=null)listener.onDownloadMedia();
                shapeVideo.setDownloading(true);
            });
            shapeVideo.setOnClickListener(v->{
                if(shapeVideo.isDownloaded())
                    NativeVideoViewerDialog.show(getContext(),path);
                else shapeVideo.performDownloadClick();
            });
            shapeVideo.setOnMessageLongClickListener(v->{
                if(listener!=null)listener.onLongPress(NativeMessageBubbleView.this);
                return true;
            });
            // Width is bounded by the message bubble; height is measured from the
            // source video's own dimensions (portrait, landscape, or square).
            parent.addView(shapeVideo,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        }
    }

    private void stopMedia() {
        if (video != null) {
            try { video.stopPlayback(); } catch (RuntimeException ignored) { }
            video = null;
        }
        if (shapeVideo != null) { shapeVideo.stop(); shapeVideo = null; }
        if(gifView!=null){gifView.stop();gifView=null;}
        if(tgsStickerView!=null){tgsStickerView.stop();tgsStickerView=null;}
        if(webmStickerView!=null){webmStickerView.stop();webmStickerView=null;}
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        bitmap = null;
        mediaImage=null;
        mediaImagePath="";
    }

    private GradientDrawable roundBackground(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(Math.max(0,radiusDp)));
        return drawable;
    }

    private void bindMessageLongPress(View target) {
        target.setLongClickable(true);
        target.setOnLongClickListener(v -> {
            if (listener != null) listener.onLongPress(NativeMessageBubbleView.this);
            return true;
        });
    }

    private TextView text(String value, int color, int size, boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(value == null ? "" : value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setIncludeFontPadding(false);
        int screenWidth=getResources().getDisplayMetrics().widthPixels;
        view.setMaxWidth(Math.min(Math.round(screenWidth*0.78f),dp(520)));
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return view;
    }

    /** Keep metadata on the last line when it fits; otherwise right-align its own line. */
    private CharSequence buildTextWithFooter(TgMessage value) {
        String body = empty(value.getText()) ? "" : value.getText();
        StringBuilder suffix = new StringBuilder(formatTime(value.getDate()));
        if (value.isPinned()) suffix.append("  📌");
        if (value.getOutgoing()) suffix.append(value.isRead() ? "  ✓✓" : "  ✓");
        String inlineSuffix = "  " + suffix;
        boolean needsOwnLine = false;
        if (!body.isEmpty()) {
            float density = getResources().getDisplayMetrics().scaledDensity;
            TextPaint bodyPaint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            bodyPaint.setTextSize(16f * density);
            int maxWidth = Math.min(Math.round(getResources().getDisplayMetrics().widthPixels * .78f), dp(520));
            try {
                StaticLayout layout = new StaticLayout(body, bodyPaint, Math.max(1, maxWidth),
                        Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
                int lastLine = Math.max(0, layout.getLineCount() - 1);
                TextPaint footerPaint = new TextPaint(bodyPaint);
                footerPaint.setTextSize(16f * density * .72f);
                float available = maxWidth - layout.getLineWidth(lastLine);
                needsOwnLine = available < footerPaint.measureText(inlineSuffix) + dp(2);
            } catch (RuntimeException ignored) {
                needsOwnLine = false;
            }
        }
        String fullText = body + (needsOwnLine ? "\n" : "  ") + suffix;
        SpannableString result = new SpannableString(fullText);
        int start = body.length() + (needsOwnLine ? 1 : 2);
        result.setSpan(new RelativeSizeSpan(.72f), start, result.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        result.setSpan(new ForegroundColorSpan(mutedColor), start, result.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (needsOwnLine) {
            result.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_OPPOSITE),
                    body.length() + 1, result.length(), android.text.Spanned.SPAN_PARAGRAPH);
        }
        if (value.getOutgoing() && value.isRead()) {
            int checks = result.length() - 2;
            result.setSpan(new ForegroundColorSpan(accentColor), checks, result.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result;
    }
    private String formatTime(int timestamp) {
        try { return new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(timestamp * 1000L)); }
        catch (RuntimeException ignored) { return ""; }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(Color.alpha(color) * alpha) << 24);
    }
    private static String safe(String value) { return value == null ? "" : value; }
    private static boolean empty(String value) { return value == null || value.isEmpty(); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (hasBeenAttached && message != null) render();
        hasBeenAttached = true;
    }

    @Override protected void onDetachedFromWindow() {
        stopMedia();
        super.onDetachedFromWindow();
    }
}
