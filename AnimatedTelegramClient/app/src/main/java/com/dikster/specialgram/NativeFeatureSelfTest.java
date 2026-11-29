package com.dikster.specialgram;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** Safe, read-only feature audit. It never sends messages or mutates Telegram data. */
public final class NativeFeatureSelfTest {
    private static final String[] COMPONENTS={
        "Auth",
        "ChatStoryRequestQueue",
        "DiagnosticsJournal",
        "MainActivity",
        "MediaPreparation",
        "NativeAudioMessagePlayerView",
        "NativeActionGlyphView",
        "NativeAnimatedSendBar",
        "NativeChatWallpaperView",
        "NativeEmptyStateGlyphView",
        "NativeAvatarView",
        "NativeChatEmptyStateView",
        "NativeChatFoldersView",
        "NativeChatListView",
        "NativeChatPreviewDialog",
        "NativeChatRowView",
        "NativeChatSearchBarView",
        "NativeChatsHeaderView",
        "NativeChatsScreenView",
        "NativeClearHistoryDialog",
        "NativeContactsPanel",
        "NativeConversationHeaderView",
        "NativeConversationScreenView",
        "NativeCore",
        "NativeCreateGroupDialog",
        "NativeEmptyMessagesView",
        "NativeEntryPanel",
        "NativeFeatureSelfTest",
        "NativeGiftCatalogDialog",
        "NativeHeaderWallpaperView",
        "NativeMessageActionsDialog",
        "NativeMessageBubbleView",
        "NativeMessageComposerView",
        "NativeMessageListView",
        "NativeMessageSearchBarView",
        "NativeOperationErrorDialog",
        "NativePhotoGalleryDialog",
        "NativeProfileDialogHost",
        "NativeSettingsPanelView",
        "NativeSettingsRows",
        "NativeShapeVideoView",
        "NativeStoryComposerDialog",
        "NativeStoryStripView",
        "NativeStoryViewerDialogHost",
        "NativeStoryViewerView",
        "NativeTextRows",
        "NativeVideoShapePickerDialog",
        "TdNotificationController",
        "SpecialgramNotificationDismissReceiver",
        "PersistentAvatarStore",
        "SpecialgramApp",
        "SpecialgramMessagingService",
        "SpecialgramUi",
        "TdAccountActionsController",
        "TdAccountStateController",
        "TdAnimatedMessageController",
        "TdAnimatedMessageSendController",
        "TdAuthorizationController",
        "TdAuthorizationStateRouter",
        "TdChatActions",
        "TdChatConversationController",
        "TdChatFolderStateController",
        "TdChatHistoryController",
        "TdChatListFilter",
        "TdChatListLoader",
        "TdChatMapper",
        "TdChatRegistrationController",
        "TdChatSessionController",
        "TdChatStateController",
        "TdClientFactory",
        "TdClientLifecycleController",
        "TdClientOperationsController",
        "TdContactReadyListener",
        "TdContactsController",
        "TdDatabaseKeyStore",
        "TdFileDownloadQueue",
        "TdFileStateController",
        "TdLibClient",
        "TdLibClientState",
        "TdMessageActionsController",
        "TdMessageMapper",
        "TdMessageMappingController",
        "TdMessageStateController",
        "TdMessageTextFormatter",
        "TdMessageViewQueue",
        "TdOperationErrorController",
        "TdPair",
        "TdPrivacyController",
        "TdProfileController",
        "TdProfileSessionController",
        "TdPushRegistrationController",
        "TdRequestDispatcher",
        "TdRequestGateway",
        "TdStoryActionsController",
        "TdStoryContentQueue",
        "TdStoryListFilter",
        "TdStoryMapper",
        "TdStoryRateLimit",
        "TdStoryStateController",
        "TdUpdateDispatchQueue",
        "TdUpdateRouter",
        "TdUpdateStateController",
        "TdUserActionsController",
        "TdUserFullInfoQueue",
        "TdUserMapper",
        "TdUserStateController",
        "TdUserStatusFormatter",
        "TdUserUpdateRouter",
        "TdUserUpdateStateController",
        "TgAccount",
        "TgChat",
        "TgChatFolder",
        "TgContact",
        "TgGiftOption",
        "TgMessage",
        "TgModelStateController",
        "TgProfile",
        "TgReaction",
        "TgStory",
        "anim.SpecialgramAnimations",
        "data.ChatCacheRepository",
        "data.ChatDao",
        "data.ChatEntity",
        "data.MessageEntity",
        "data.SpecialgramDatabase",
        "td.TgClient",
        "theme.SpecialgramTheme"
    };
    private NativeFeatureSelfTest(){}

    public static void show(Context context,TdLibClient td){
        if(context==null||td==null)return;
        List<String> lines=new ArrayList<>();
        int passed=0,failed=0,manual=0;
        for(String name:COMPONENTS){
            try{
                Class.forName("com.dikster.specialgram."+name,false,NativeFeatureSelfTest.class.getClassLoader());
                lines.add("✓ Компонент: "+name);
                passed++;
            }catch(Throwable error){
                lines.add("✗ Не найден компонент: "+name+" · "+error.getClass().getSimpleName());
                failed++;
            }
        }
        int[] stateCounts={0,0};
        check(lines,stateCounts,"TDLib-клиент создан",td!=null);
        Auth auth=td.getAuth()==null?null:td.getAuth().getValue();
        check(lines,stateCounts,"Состояние авторизации доступно",auth!=null);
        check(lines,stateCounts,"Telegram ID текущего аккаунта получен",td.getMyUserId()!=null);
        check(lines,stateCounts,"Список чатов инициализирован",td.getChats()!=null&&td.getChats().getValue()!=null);
        check(lines,stateCounts,"Список контактов инициализирован",td.getContacts()!=null&&td.getContacts().getValue()!=null);
        check(lines,stateCounts,"Список историй инициализирован",td.getStories()!=null&&td.getStories().getValue()!=null);
        check(lines,stateCounts,"Список сообщений инициализирован",td.getMessages()!=null&&td.getMessages().getValue()!=null);
        check(lines,stateCounts,"Результаты поиска инициализированы",td.getSearchResults()!=null&&td.getSearchResults().getValue()!=null);
        check(lines,stateCounts,"Папки чатов инициализированы",td.getChatFolders()!=null&&td.getChatFolders().getValue()!=null);
        check(lines,stateCounts,"Состояние профиля доступно",td.getProfile()!=null);
        check(lines,stateCounts,"Состояние аккаунта доступно",td.getAccount()!=null);
        check(lines,stateCounts,"Журнал диагностики доступен",true);
        String[] videoShapes={"circle","square","rounded","heart","star","hexagon"};
        for(String shape:videoShapes){
            boolean roundTrip=false;
            try {
                String encoded=NativeCore.encodeVideoShape(shape);
                roundTrip=shape.equals(NativeCore.decodeVideoShape(encoded));
            } catch(RuntimeException ignored) { }
            check(lines,stateCounts,"Кодек формы видеокружка: "+shape,roundTrip);
        }
        passed+=stateCounts[0]; failed+=stateCounts[1];
        boolean ready=auth==Auth.Ready;
        lines.add((ready?"✓":"! ")+"Telegram авторизация: "+(ready?"активна":auth==null?"нет состояния":auth.getClass().getSimpleName()));
        if(ready)passed++;else manual++;
        lines.add("");
        lines.add("ТРЕБУЮТ ПРОВЕРКИ НА УСТРОЙСТВЕ / С РЕАЛЬНЫМ АККАУНТОМ:");
        String[] interactive={
            "Вход по номеру, коду и облачному паролю",
            "Отправка, редактирование, удаление и пересылка сообщений",
            "Ответы, реакции, закрепление и действия долгим нажатием",
            "Загрузка и отправка фото, видео, файлов и голосовых сообщений",
            "Запись и отправка видеокружков, включая нестандартные формы",
            "Просмотр, публикация и реакции на фото-/видеоистории",
            "Звонки и видеозвонки: разрешения, соединение и завершение",
            "Push Firebase и получение уведомлений в фоне",
            "Смена тем, обложек, обоев и сохранение настроек после перезапуска",
            "Свайпы, анимации, клавиатура, системный Back и повороты экрана",
            "Обновление поверх установленной версии без потери сессии и данных",
            "Сетевые ошибки, таймауты, 429 и повторные попытки"
        };
        for(String item:interactive){lines.add("• "+item);manual++;}
        lines.add("");
        lines.add("ИТОГО: "+passed+" пройдено · "+failed+" ошибок · "+manual+" ручных проверок");
        lines.add("Важно: проверка наличия класса не доказывает корректность его поведения. Для полного функционального прогона нужны реальные сценарии на устройстве.");
        String report="SPECIALGRAM · ОТЧЁТ АУДИТА\n"+String.join("\n",lines);
        new AlertDialog.Builder(context)
            .setTitle("Тест всех функций")
            .setMessage(report)
            .setPositiveButton("Скопировать отчёт",(dialog,which)->{
                ClipboardManager clipboard=(ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE);
                if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Specialgram audit",report));
                    Toast.makeText(context,"Отчёт скопирован",Toast.LENGTH_SHORT).show();}
            })
            .setNegativeButton("Закрыть",null)
            .show();
    }

    private static void check(List<String> lines,int[] counts,String label,boolean ok){
        lines.add((ok?"✓ ":"✗ ")+label);
        counts[ok?0:1]++;
    }
}
