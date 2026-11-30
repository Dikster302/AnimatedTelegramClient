package com.dikster.specialgram;

/** TDLib authorization states exposed as Java types to the native application layer. */
public class Auth {
    public static final Auth Loading=new Auth();
    public static final Auth Phone=new Auth();
    public static final Auth Code=new Auth();
    public static final Auth Password=new Auth();
    public static final Auth Email=new Auth();
    public static final Auth EmailCode=new Auth();
    public static final Auth Ready=new Auth();

    public static final class Registration extends Auth {
        private final String termsText;
        private final int minimumAge;
        public Registration(String termsText, int minimumAge) {
            this.termsText = termsText == null ? "" : termsText;
            this.minimumAge = Math.max(0, minimumAge);
        }
        public String getTermsText() { return termsText; }
        public int getMinimumAge() { return minimumAge; }
    }

    public static final class DeviceConfirmation extends Auth {
        private final String link;
        public DeviceConfirmation(String link){this.link=link==null?"":link;}
        public String getLink(){return link;}
    }

    private Auth(){}

    public static final class Error extends Auth {
        private final String text;
        public Error(String text){this.text=text==null?"Неизвестная ошибка":text;}
        public String getText(){return text;}
    }
}
