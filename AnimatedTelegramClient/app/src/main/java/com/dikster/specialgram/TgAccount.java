package com.dikster.specialgram;

import java.util.Objects;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable current-account profile model. */
public final class TgAccount {
    private final String name,username,phone,bio,avatarPath,firstName,lastName,birthdate;
    private final boolean premium,verified;
    private final List<String> photoPaths,gifts;
    public TgAccount(String name,String username,String phone,boolean premium,boolean verified,
                     String bio,String avatarPath,String firstName,String lastName){
        this(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,Collections.emptyList(),"",Collections.emptyList());
    }
    public TgAccount(String name,String username,String phone,boolean premium,boolean verified,
                     String bio,String avatarPath,String firstName,String lastName,List<String> photoPaths){
        this(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,photoPaths,"",Collections.emptyList());
    }
    public TgAccount(String name,String username,String phone,boolean premium,boolean verified,
                     String bio,String avatarPath,String firstName,String lastName,List<String> photoPaths,String birthdate){
        this(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,photoPaths,birthdate,Collections.emptyList());
    }
    public TgAccount(String name,String username,String phone,boolean premium,boolean verified,
                     String bio,String avatarPath,String firstName,String lastName,List<String> photoPaths,String birthdate,List<String> gifts){
        this.name=safe(name);this.username=safe(username);this.phone=safe(phone);this.premium=premium;
        this.verified=verified;this.bio=safe(bio);this.avatarPath=safe(avatarPath);
        this.firstName=safe(firstName);this.lastName=safe(lastName);this.birthdate=safe(birthdate);
        this.photoPaths=Collections.unmodifiableList(photoPaths==null?new ArrayList<>():new ArrayList<>(photoPaths));
        this.gifts=Collections.unmodifiableList(gifts==null?new ArrayList<>():new ArrayList<>(gifts));
    }
    public String getName(){return name;}public String getUsername(){return username;}public String getPhone(){return phone;}
    public boolean isPremium(){return premium;}public boolean isVerified(){return verified;}
    public String getBio(){return bio;}public String getAvatarPath(){return avatarPath;}
    public String getFirstName(){return firstName;}public String getLastName(){return lastName;}
    public List<String> getPhotoPaths(){return photoPaths;}public String getBirthdate(){return birthdate;}public List<String> getGifts(){return gifts;}
    public TgAccount withPhotoPaths(List<String> paths){
        return new TgAccount(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,paths,birthdate,gifts);
    }
    public TgAccount withPhotoPath(int index,String path){
        List<String> paths=new ArrayList<>(photoPaths);
        while(paths.size()<=index)paths.add("");
        paths.set(index,safe(path));
        return withPhotoPaths(paths);
    }
    public TgAccount withBirthdate(String value){
        return new TgAccount(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,photoPaths,value,gifts);
    }
    public TgAccount withGifts(List<String> values){
        return new TgAccount(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,photoPaths,birthdate,values);
    }
    @Override public boolean equals(Object o){if(this==o)return true;if(!(o instanceof TgAccount))return false;
        TgAccount v=(TgAccount)o;return premium==v.premium&&verified==v.verified&&name.equals(v.name)
                &&username.equals(v.username)&&phone.equals(v.phone)&&bio.equals(v.bio)&&avatarPath.equals(v.avatarPath)
                &&firstName.equals(v.firstName)&&lastName.equals(v.lastName)&&birthdate.equals(v.birthdate)&&photoPaths.equals(v.photoPaths)&&gifts.equals(v.gifts);}
    @Override public int hashCode(){return Objects.hash(name,username,phone,premium,verified,bio,avatarPath,firstName,lastName,birthdate,photoPaths,gifts);}
    private static String safe(String v){return v==null?"":v;}
}
