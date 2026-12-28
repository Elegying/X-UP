package io.github.jared.xlowerseek;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;

public final class ModuleStatusActivity extends Activity {
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refresh=this::render;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener changed=(prefs,key)->{
        main.removeCallbacks(refresh);main.post(refresh);
    };
    @Override public void onCreate(Bundle state){super.onCreate(state);}
    @Override protected void onResume(){
        super.onResume();CompatibilityStatus.preferences(this).registerOnSharedPreferenceChangeListener(changed);render();
    }
    @Override protected void onPause(){
        CompatibilityStatus.preferences(this).unregisterOnSharedPreferenceChangeListener(changed);main.removeCallbacks(refresh);super.onPause();
    }
    private void render(){
        SettingsUi ui=new SettingsUi(this,"状态与帮助","检查配置连接和 X 版本",true);
        LinearLayout card=ui.section("当前环境");
        ui.info(card,"X-UP",BuildConfig.VERSION_NAME+" · Xposed API 102");
        ui.info(card,"设置服务",SettingsStore.isShared()?"已连接 LSPosed":"未连接，请检查模块是否启用。");
        try{
            android.content.pm.PackageInfo x=getPackageManager().getPackageInfo("com.twitter.android",0);
            ui.info(card,"X 版本",x.versionName+" · 自动检查兼容性");
            android.content.SharedPreferences status=CompatibilityStatus.preferences(this);
            LinearLayout compatibility=ui.section("最近一次 X 启动检测");
            if(CompatibilityStatus.current(status,x)&&status.getLong("scan_request",0)>=SettingsStore.compatibilityRevision(this)){
                ui.info(compatibility,"检测时间",java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(status.getLong("checked",0))));
                int loaded=0;for(String key:CompatibilityStatus.FEATURES.keySet())if(status.getBoolean(key,false)&&!status.getBoolean("runtime."+key,false))loaded++;
                ui.info(compatibility,"兼容结果",loaded+" / "+CompatibilityStatus.FEATURES.size()+" 项加载正常"+(loaded<CompatibilityStatus.FEATURES.size()?" · 部分功能需要适配":""));
                for(java.util.Map.Entry<String,String> feature:CompatibilityStatus.FEATURES.entrySet()) {
                    String key=feature.getKey();
                    ui.info(compatibility,feature.getValue(),(status.getBoolean("runtime."+key,false)?"运行异常 · ":status.getBoolean(key,false)?"已加载 · ":"未加载 · ")+status.getString("detail."+key,"未提供检测详情"));
                }
                ui.info(compatibility,"检测说明","X 更新后会自动重新识别入口。缓存校验失败会重试一次，回调异常会在下次启动时重扫该项。多个候选同时匹配时，保留 X 原行为。加载结果不代表所有场景的实际效果。连续点按失效不会停用基础双击。");
            }else ui.info(compatibility,status.contains("x_version")?"X、插件或检测请求已更新":"等待首次检测","请先打开 X-UP，再完全退出并重新打开 X。若持续等待，请在系统应用设置中允许 X-UP 自启动，并将省电策略设为“无限制”，然后重试。更新后会重新检测。");
        }
        catch(android.content.pm.PackageManager.NameNotFoundException e){ui.info(card,"X 版本","未安装 X");}
        LinearLayout actions=ui.section("兼容恢复");
        ui.button(actions,"下次启动 X 时完整重新扫描",true).setOnClickListener(v->{
            if(SettingsStore.requestCompatibilityScan(this)) {
                ui.details("已请求重新扫描",SettingsStore.isShared()?"请完全退出并重新打开 X。下次启动会绕过全部旧匹配缓存，重新检查各项功能。不会清除 X 数据、模型或设置。":"请求已保存在本机。请先恢复 LSPosed 设置服务连接，再完全退出并重新打开 X。");
                render();
            }else ui.details("未保存","请稍后重试。");
        });
        ui.navigation(actions,"检查插件更新","结构发生较大变化时，仍需要更新插件。",()->startActivity(new android.content.Intent(this,UpdateActivity.class)));
        ui.navigation(actions,"复制兼容报告","仅含版本、加载状态及诊断原因，不含帖子与账号。",()->{
            android.content.SharedPreferences saved=CompatibilityStatus.preferences(this);
            boolean current=false;
            try {current=CompatibilityStatus.current(saved,getPackageManager().getPackageInfo("com.twitter.android",0))&&saved.getLong("scan_request",0)>=SettingsStore.compatibilityRevision(this);}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
            StringBuilder report=new StringBuilder(current?"当前检测记录\n":"历史检测记录，等待重新检测\n").append("X-UP ").append(BuildConfig.VERSION_NAME).append("\n检测启动时间: ").append(saved.getLong("started",0)).append("\nX code: ").append(saved.getLong("x_version",0)).append("\n");
            for(java.util.Map.Entry<String,String> feature:CompatibilityStatus.FEATURES.entrySet())report.append(feature.getValue()).append(": ").append(saved.getBoolean("runtime."+feature.getKey(),false)?"运行异常":saved.getBoolean(feature.getKey(),false)?"已加载":"未加载").append(" · ").append(saved.getString("detail."+feature.getKey(),"等待检测")).append('\n');
            ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("X-UP 兼容报告",report.toString()));
            Toast.makeText(this,"兼容报告已复制",Toast.LENGTH_SHORT).show();
        });
        ui.info(ui.section("启用步骤"),"安装或更新后","在 LSPosed 启用 X-UP 并勾选 X，然后完全退出并重新打开 X。");
        LinearLayout background=ui.section("HyperOS 后台设置");
        ui.info(background,"自启动与省电策略","在系统应用设置中找到 X-UP，开启“自启动”（部分版本称“后台自启动”），并将省电策略设为“无限制”。菜单名称可能因系统版本不同而变化。\n\n用于减少本地翻译、视频下载或状态检测被后台限制的情况。设置后先打开一次 X-UP，再返回 X；仍不可用时完全退出并重新打开 X。这些设置不能保证所有系统版本均不再限制后台运行。");
        LinearLayout help=ui.section("使用说明");
        ui.navigation(help,"设置何时生效","",()->ui.details("生效时间","设置修改后自动保存。功能开关实时同步；最新评论会调用 X 的原生排序动作。关闭下载图标不取消正在保存的视频。设置服务连接不代表每个注入功能已成功加载。"));
        ui.navigation(help,"翻译范围与隐私","",()->ui.details("翻译范围与隐私","默认选用 Google ML Kit 本地翻译，也可选择腾讯 HY-MT2 或 OPUS-MT，模型单独下载。覆盖升级保留已保存的引擎选择。X 原生自动翻译为可选联网备用，两者不能同时开启。原生模式覆盖范围由 X 决定。\n\n本地引擎在手机处理帖子、简介、通知和私信等可见文字；不上传到翻译接口。腾讯引擎还可参考已加载的上级回复和引用。输入框、图片不处理；特殊自绘内容可能无法识别。\n\n腾讯约 462 MB，OPUS 约 136 MB；Google 语言包由 SDK 管理。覆盖升级保留模型，进入后台 2 分钟后释放运行内存。日志不记录正文，译文仅在内存缓存；图片和特殊自绘内容不在当前覆盖保证内。"));
        ui.navigation(help,"去广告范围","",()->ui.details("去广告范围","过滤统一时间线中的推广帖、推广用户、推广趋势与图片广告，包括模块内明确标记的广告项。开关实时同步，保留原始数据。视频贴片、独立广告页与其他特殊展示入口尚未覆盖。"));
        ui.navigation(help,"手势说明","",()->ui.details("手势说明","下半区双击和原右侧双击只快进一次，左上区域保持 X 原行为。滑动与长按仅针对全屏视频；长按 2× 不显示中央提示，松手恢复之前速度。"));
    }
}
