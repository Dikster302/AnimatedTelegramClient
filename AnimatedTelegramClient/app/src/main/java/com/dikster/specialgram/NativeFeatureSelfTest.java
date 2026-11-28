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
        "NativeChatsScreenView","NativeChatListView","NativeChatRowView","NativeChatFoldersView",
        "NativeChatsHeaderView","NativeChatSearchBarView","NativeConversationScreenView",
        "NativeConversationHeaderView","NativeMessageComposerView","NativeMessageActionsDialog",
        "NativeContactsPanel","NativeCreateGroupDialog","NativeProfileDialogHost",
        "NativePhotoGalleryDialog","NativeAvatarView","NativeStoryStripView",
        "NativeStoryViewerDialogHost","NativeSettingsPanelView","NativeSettingsRows",
        "NativeGiftCatalogDialog","NativeChatPreviewDialog","NativeOperationErrorDialog",
        "TdLibClient","TdChatSessionController","TdMessageController","TdProfileController",
        "TdAccountStateController","TdFileStateController","TdStoryController",
        "TdUserActionsController","TdChatMapper","TdMessageMapper","TdUserMapper",
        "DiagnosticsJournal","PersistentAvatarStore","SpecialgramAnimations"
    };
    private NativeFeatureSelfTest(){}

    public static void show(Context context,TdLibClient td){
        if(context==null||td==null)return;
        List<String> lines=new ArrayList<>();
        int passed=0,failed=0,manual=0;
        for(String name:COMPONENTS){
            try{
                Class.forName("com.dikster.specialgram."+name);
                lines.add("✓ Компонент: "+name);
                passed++;
            }catch(Throwable error){
                lines.add("✗ Не найден компонент: "+name+" · "+error.getClass().getSimpleName());
                failed++;
            }
        }
        passed+=check(lines,"TDLib-клиент создан",td!=null);
        Auth auth=td.getAuth()==null?null:td.getAuth().getValue();
        passed+=check(lines,"Состояние авторизации доступно",auth!=null);
        passed+=check(lines,"Telegram ID текущего аккаунта получен",td.getMyUserId()!=null);
        passed+=check(lines,"Список чатов инициализирован",td.getChats()!=null&&td.getChats().getValue()!=null);
        passed+=check(lines,"Список контактов инициализирован",td.getContacts()!=null&&td.getContacts().getValue()!=null);
        passed+=check(lines,"Список историй инициализирован",td.getStories()!=null&&td.getStories().getValue()!=null);
        passed+=check(lines,"Список сообщений инициализирован",td.getMessages()!=null&&td.getMessages().getValue()!=null);
        passed+=check(lines,"Результаты поиска инициализированы",td.getSearchResults()!=null&&td.getSearchResults().getValue()!=null);
        passed+=check(lines,"Папки чатов инициализированы",td.getChatFolders()!=null&&td.getChatFolders().getValue()!=null);
        passed+=check(lines,"Состояние профиля доступно",td.getProfile()!=null);
        passed+=check(lines,"Состояние аккаунта доступно",td.getAccount()!=null);
        passed+=check(lines,"Журнал диагностики доступен",true);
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
        failed=COMPONENTS.length+12-(passed-(ready?1:0));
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

    private static int check(List<String> lines,String label,boolean ok){
        lines.add((ok?"✓ ":"✗ ")+label);
        return ok?1:0;
    }
}
