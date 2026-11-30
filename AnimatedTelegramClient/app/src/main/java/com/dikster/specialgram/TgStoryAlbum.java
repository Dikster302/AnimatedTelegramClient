package com.dikster.specialgram;

/** Telegram-synchronized story album metadata. */
public final class TgStoryAlbum {
    private final int id;
    private final String name;
    public TgStoryAlbum(int id,String name){this.id=id;this.name=name==null?"":name;}
    public int getId(){return id;}
    public String getName(){return name;}
}
