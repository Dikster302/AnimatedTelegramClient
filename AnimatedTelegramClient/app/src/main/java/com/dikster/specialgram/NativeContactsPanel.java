package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.BaseAdapter;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Native Java contacts screen with incremental search and TDLib contact rows. */
public final class NativeContactsPanel extends LinearLayout {
    public interface Listener {
        void onQuery(String query);
        void onOpen(TgContact contact);
        default void onInviteFriends() { }
        default void onOpenRecentCalls() { }
    }

    private final LinearLayout actionCard;
    private final TextView sectionTitle;
    private final List<TextView> actionIcons=new ArrayList<>();
    private final List<TextView> actionLabels=new ArrayList<>();
    private final List<TextView> actionArrows=new ArrayList<>();
    private final View actionDivider;
    private final EditText search;
    private final LinearLayout searchBox;
    private final SearchIconView searchIcon;
    private final ListView list;
    private final BaseAdapter adapter;
    private final TextView empty;
    private List<TgContact> contacts = new ArrayList<>();
    private Listener listener;
    private boolean changingText;
    private int textColor, mutedColor, accentColor, panelColor;

    public NativeContactsPanel(Context context, List<TgContact> contacts, String query,
                               int background, int text, int muted, int accent, int panel,
                               Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        this.textColor=text; this.mutedColor=muted; this.accentColor=accent; this.panelColor=panel;
        setBackgroundColor(background);
        actionCard=new LinearLayout(context);
        actionCard.setOrientation(VERTICAL);
        actionCard.setBackground(rounded(panelColor,18));
        LayoutParams actionParams=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        actionParams.setMargins(dp(14),dp(10),dp(14),dp(8));
        addView(actionCard,actionParams);
        addQuickAction("♙","Пригласить друзей",true);
        actionDivider=new View(context);
        actionDivider.setBackgroundColor(Color.luminance(textColor)>.5f?0x22FFFFFF:0x22000000);
        LayoutParams actionDividerParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(1));
        actionDividerParams.leftMargin=dp(68);
        actionCard.addView(actionDivider,actionDividerParams);
        addQuickAction("☎","Недавние звонки",false);

        searchBox=new LinearLayout(context);
        searchBox.setOrientation(HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(dp(12),0,dp(8),0);
        GradientDrawable input = new GradientDrawable();
        input.setColor(panelColor);
        input.setCornerRadius(dp(28));
        searchBox.setBackground(input);
        searchIcon=new SearchIconView(context,mutedColor);
        searchBox.addView(searchIcon,new LayoutParams(dp(22),dp(22)));
        search = new EditText(context);
        search.setSingleLine(true);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setTextSize(16);
        search.setIncludeFontPadding(false);
        search.setTextColor(textColor);
        search.setHintTextColor(mutedColor);
        search.setHint("Поиск контактов");
        search.setContentDescription("Поиск по контактам");
        search.setPadding(dp(9), dp(8), dp(8), dp(8));
        search.setBackgroundColor(Color.TRANSPARENT);
        searchBox.addView(search,new LayoutParams(0,LayoutParams.MATCH_PARENT,1f));
        LayoutParams searchParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(48));
        searchParams.leftMargin=dp(12); searchParams.rightMargin=dp(12);
        searchParams.topMargin=dp(5); searchParams.bottomMargin=dp(8);
        addView(searchBox, searchParams);

        sectionTitle=text("По времени захода",mutedColor,13,true);
        sectionTitle.setPadding(dp(18),dp(8),dp(18),dp(8));
        addView(sectionTitle,new LayoutParams(LayoutParams.MATCH_PARENT,dp(38)));

        android.widget.FrameLayout content = new android.widget.FrameLayout(context);
        list = new ListView(context);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(0,dp(2),0,dp(8));
        list.setVerticalScrollBarEnabled(false);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return contacts.size(); }
            @Override public Object getItem(int position) { return contacts.get(position); }
            @Override public long getItemId(int position) { return contacts.get(position).getId(); }
            @Override public boolean hasStableIds() { return true; }
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                ContactRow row=convertView instanceof ContactRow?(ContactRow)convertView:new ContactRow(getContext());
                row.bind(contacts.get(position));
                return row;
            }
        };
        list.setAdapter(adapter);
        content.addView(list, new android.widget.FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        empty = text("Контакты не найдены", mutedColor, 14, false);
        empty.setGravity(Gravity.CENTER);
        content.addView(empty, new android.widget.FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                if (!changingText && NativeContactsPanel.this.listener != null)
                    NativeContactsPanel.this.listener.onQuery(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        update(contacts, query, background, text, muted, accent, panel, listener);
    }

    public void update(List<TgContact> values, String query, int background,
                       int text, int muted, int accent, int panel, Listener callback) {
        this.listener=callback;
        boolean styleChanged = textColor != text || mutedColor != muted
                || accentColor != accent || panelColor != panel;
        this.textColor=text; this.mutedColor=muted; this.accentColor=accent; this.panelColor=panel;
        setBackgroundColor(background);
        sectionTitle.setTextColor(mutedColor);empty.setTextColor(mutedColor);
        actionCard.setBackground(rounded(panelColor,18));
        actionDivider.setBackgroundColor(Color.luminance(textColor)>.5f?0x22FFFFFF:0x22000000);
        for(TextView icon:actionIcons)icon.setBackground(rounded(accentColor,13));
        for(TextView label:actionLabels)label.setTextColor(textColor);
        for(TextView arrow:actionArrows)arrow.setTextColor(mutedColor);
        search.setTextColor(textColor);search.setHintTextColor(mutedColor);
        GradientDrawable searchBackground=new GradientDrawable();
        searchBackground.setColor(panelColor);searchBackground.setCornerRadius(dp(24));
        searchBox.setBackground(searchBackground);
        searchIcon.setColor(mutedColor);
        if (!query.equals(search.getText().toString())) {
            changingText=true;
            search.setText(query);
            search.setSelection(search.length());
            changingText=false;
        }
        List<TgContact> next = values == null ? new ArrayList<>() : new ArrayList<>(values);
        if (styleChanged || !next.equals(contacts)) {
            contacts=next;
            adapter.notifyDataSetChanged();
        }
        empty.setVisibility(contacts.isEmpty() ? VISIBLE : GONE);
    }

    private void addQuickAction(String glyph,String label,boolean invite){
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14),dp(8),dp(14),dp(8));
        row.setMinimumHeight(dp(76));
        row.setFocusable(true);row.setClickable(true);
        row.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
        TextView icon=text(glyph,Color.WHITE,21,true);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable iconBackground=new GradientDrawable();
        iconBackground.setColor(accentColor);iconBackground.setCornerRadius(dp(13));
        icon.setBackground(iconBackground);
        actionIcons.add(icon);
        row.addView(icon,new LayoutParams(dp(42),dp(42)));
        TextView title=text(label,textColor,16,true);
        actionLabels.add(title);
        LayoutParams titleParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        titleParams.leftMargin=dp(14);
        row.addView(title,titleParams);
        TextView arrow=text("›",mutedColor,25,false);
        arrow.setGravity(Gravity.CENTER);
        actionArrows.add(arrow);
        row.addView(arrow,new LayoutParams(dp(28),dp(42)));
        row.setContentDescription(label);
        row.setOnClickListener(v->{
            if(listener==null)return;
            if(invite)listener.onInviteFriends();else listener.onOpenRecentCalls();
        });
        actionCard.addView(row,new LayoutParams(LayoutParams.MATCH_PARENT,dp(76)));
    }

    private GradientDrawable rounded(int color,int radius){
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color);drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private final class SearchIconView extends View {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int color;
        SearchIconView(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            paint.setColor(color);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f*d);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            canvas.drawCircle(cx-1.5f*d,cy-1.5f*d,6*d,paint);
            canvas.drawLine(cx+3*d,cy+3*d,cx+8*d,cy+8*d,paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
        }
    }

    /** Recycled contact row; rebinding updates the avatar and text without rebuilding the view tree. */
    private final class ContactRow extends LinearLayout {
        private final LinearLayout row,titleRow,details;
        private final NativeAvatarView avatar;
        private final TextView name,premium,subtitle;
        private final View divider;
        private TgContact contact;

        ContactRow(Context context){
            super(context);
            setOrientation(VERTICAL);
            row=new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16),dp(9),dp(16),dp(9));
            row.setMinimumHeight(dp(64));
            row.setFocusable(true);row.setClickable(true);
            row.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,8f));
            avatar=new NativeAvatarView(context,"","?",0,48,false,false,false,panelColor);
            row.addView(avatar,new LayoutParams(dp(48),dp(48)));
            details=new LinearLayout(context);details.setOrientation(VERTICAL);
            LayoutParams detailsParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
            detailsParams.leftMargin=dp(13);row.addView(details,detailsParams);
            titleRow=new LinearLayout(context);titleRow.setGravity(Gravity.CENTER_VERTICAL);
            name=text("",textColor,15,true);name.setSingleLine(true);
            name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            name.setIncludeFontPadding(false);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleRow.addView(name,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
            premium=text("✦",0xFFB58CFF,12,false);
            premium.setPadding(dp(5),0,0,0);
            premium.setContentDescription("Telegram Premium");
            titleRow.addView(premium,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
            details.addView(titleRow);
            subtitle=text("",mutedColor,12,false);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitle.setIncludeFontPadding(false);
            LayoutParams subtitleParams=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
            subtitleParams.topMargin=dp(4);
            details.addView(subtitle,subtitleParams);
            row.setOnClickListener(v->{if(listener!=null&&contact!=null)listener.onOpen(contact);});
            addView(row);
            divider=new View(context);divider.setBackgroundColor(Color.luminance(textColor)>.5f?0x33FFFFFF:0x22000000);
            LayoutParams dividerParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(1));
            dividerParams.leftMargin=dp(76);addView(divider,dividerParams);
        }

        void bind(TgContact value){
            contact=value;
            String displayName=value.getName();
            avatar.update(value.getAvatarPath(),first(displayName),value.getId(),48,value.isOnline(),false,false,panelColor);
            name.setText(displayName);
            premium.setVisibility(value.isPremium()?VISIBLE:GONE);
            String status=value.isOnline()?"в сети":
                    !empty(value.getStatus())?value.getStatus():
                    !empty(value.getUsername())?"@"+value.getUsername():value.getPhone();
            subtitle.setText(status);
            subtitle.setTextColor(value.isOnline()?0xFF35C759:mutedColor);
            row.setContentDescription("Контакт: "+displayName
                    +(empty(value.getUsername())?"":", @"+value.getUsername()));
            name.setTextColor(textColor);
            divider.setBackgroundColor((mutedColor&0x00FFFFFF)|0x29000000);
        }
    }

    private TextView text(String value,int color,int size,boolean bold) {
        TextView view=new TextView(getContext());
        view.setText(value == null ? "" : value); view.setTextColor(color); view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return view;
    }
    private String first(String value) { return value == null || value.isEmpty() ? "?" : value.substring(0,1).toUpperCase(); }
    private boolean empty(String value) { return value == null || value.trim().isEmpty(); }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
