package com.minddump.app;

import android.app.Activity;
import android.app.Service;
import android.view.View;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import com.minddump.app.di.AppModule_ProvideAccessibilityStatusCheckerFactory;
import com.minddump.app.di.AppModule_ProvideBootRecoveryCoordinatorFactory;
import com.minddump.app.di.AppModule_ProvideBootRecoveryStateStoreFactory;
import com.minddump.app.share.ShareIngressActivity;
import com.minddump.app.web.MindDumpWebBridge;
import com.minddump.core.data.CapsuleRepository;
import com.minddump.core.data.local.CapsuleMediaItemDao;
import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.MindDumpDatabase;
import com.minddump.core.data.local.PendingRemoteDeletionDao;
import com.minddump.core.data.local.ReminderDao;
import com.minddump.core.data.local.TodoItemDao;
import com.minddump.core.data.local.TriggerSettingsDao;
import com.minddump.core.di.DatabaseModule_ProvideCapsuleMediaItemDaoFactory;
import com.minddump.core.di.DatabaseModule_ProvideDatabaseFactory;
import com.minddump.core.di.DatabaseModule_ProvideFlashCapsuleDaoFactory;
import com.minddump.core.di.DatabaseModule_ProvidePendingRemoteDeletionDaoFactory;
import com.minddump.core.di.DatabaseModule_ProvideReminderDaoFactory;
import com.minddump.core.di.DatabaseModule_ProvideTodoItemDaoFactory;
import com.minddump.core.di.DatabaseModule_ProvideTriggerSettingsDaoFactory;
import com.minddump.core.di.RepositoryModule_ProvideCapsuleRepositoryFactory;
import com.minddump.core.di.SettingsModule_ProvideTriggerRouterFactory;
import com.minddump.core.di.SettingsModule_ProvideTriggerSettingsStoreFactory;
import com.minddump.core.di.VoiceModule_ProvideSherpaVoiceCaptureFactory;
import com.minddump.core.settings.TriggerSettingsStore;
import com.minddump.core.trigger.domain.TriggerRouter;
import com.minddump.core.voice.SherpaOfflineVoiceCapture;
import com.minddump.service.BootCompletedReceiver;
import com.minddump.service.BootCompletedReceiver_MembersInjector;
import com.minddump.service.CapsuleReminderReceiver;
import com.minddump.service.CapsuleReminderReceiver_MembersInjector;
import com.minddump.service.VolumeKeyAccessibilityService;
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator;
import com.minddump.service.a11y.recovery.BootRecoveryStateStore;
import com.minddump.service.settings.AccessibilityStatusChecker;
import dagger.hilt.android.ActivityRetainedLifecycle;
import dagger.hilt.android.ViewModelLifecycle;
import dagger.hilt.android.internal.builders.ActivityComponentBuilder;
import dagger.hilt.android.internal.builders.ActivityRetainedComponentBuilder;
import dagger.hilt.android.internal.builders.FragmentComponentBuilder;
import dagger.hilt.android.internal.builders.ServiceComponentBuilder;
import dagger.hilt.android.internal.builders.ViewComponentBuilder;
import dagger.hilt.android.internal.builders.ViewModelComponentBuilder;
import dagger.hilt.android.internal.builders.ViewWithFragmentComponentBuilder;
import dagger.hilt.android.internal.lifecycle.DefaultViewModelFactories;
import dagger.hilt.android.internal.lifecycle.DefaultViewModelFactories_InternalFactoryFactory_Factory;
import dagger.hilt.android.internal.managers.ActivityRetainedComponentManager_LifecycleModule_ProvideActivityRetainedLifecycleFactory;
import dagger.hilt.android.internal.managers.SavedStateHandleHolder;
import dagger.hilt.android.internal.modules.ApplicationContextModule;
import dagger.hilt.android.internal.modules.ApplicationContextModule_ProvideContextFactory;
import dagger.internal.DaggerGenerated;
import dagger.internal.DoubleCheck;
import dagger.internal.Preconditions;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava",
    "cast",
    "deprecation",
    "nullness:initialization.field.uninitialized"
})
public final class DaggerMindDumpApp_HiltComponents_SingletonC {
  private DaggerMindDumpApp_HiltComponents_SingletonC() {
  }

  public static Builder builder() {
    return new Builder();
  }

  public static final class Builder {
    private ApplicationContextModule applicationContextModule;

    private Builder() {
    }

    public Builder applicationContextModule(ApplicationContextModule applicationContextModule) {
      this.applicationContextModule = Preconditions.checkNotNull(applicationContextModule);
      return this;
    }

    public MindDumpApp_HiltComponents.SingletonC build() {
      Preconditions.checkBuilderRequirement(applicationContextModule, ApplicationContextModule.class);
      return new SingletonCImpl(applicationContextModule);
    }
  }

  private static final class ActivityRetainedCBuilder implements MindDumpApp_HiltComponents.ActivityRetainedC.Builder {
    private final SingletonCImpl singletonCImpl;

    private SavedStateHandleHolder savedStateHandleHolder;

    private ActivityRetainedCBuilder(SingletonCImpl singletonCImpl) {
      this.singletonCImpl = singletonCImpl;
    }

    @Override
    public ActivityRetainedCBuilder savedStateHandleHolder(
        SavedStateHandleHolder savedStateHandleHolder) {
      this.savedStateHandleHolder = Preconditions.checkNotNull(savedStateHandleHolder);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.ActivityRetainedC build() {
      Preconditions.checkBuilderRequirement(savedStateHandleHolder, SavedStateHandleHolder.class);
      return new ActivityRetainedCImpl(singletonCImpl, savedStateHandleHolder);
    }
  }

  private static final class ActivityCBuilder implements MindDumpApp_HiltComponents.ActivityC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private Activity activity;

    private ActivityCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
    }

    @Override
    public ActivityCBuilder activity(Activity activity) {
      this.activity = Preconditions.checkNotNull(activity);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.ActivityC build() {
      Preconditions.checkBuilderRequirement(activity, Activity.class);
      return new ActivityCImpl(singletonCImpl, activityRetainedCImpl, activity);
    }
  }

  private static final class FragmentCBuilder implements MindDumpApp_HiltComponents.FragmentC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private Fragment fragment;

    private FragmentCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
    }

    @Override
    public FragmentCBuilder fragment(Fragment fragment) {
      this.fragment = Preconditions.checkNotNull(fragment);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.FragmentC build() {
      Preconditions.checkBuilderRequirement(fragment, Fragment.class);
      return new FragmentCImpl(singletonCImpl, activityRetainedCImpl, activityCImpl, fragment);
    }
  }

  private static final class ViewWithFragmentCBuilder implements MindDumpApp_HiltComponents.ViewWithFragmentC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final FragmentCImpl fragmentCImpl;

    private View view;

    private ViewWithFragmentCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl,
        FragmentCImpl fragmentCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
      this.fragmentCImpl = fragmentCImpl;
    }

    @Override
    public ViewWithFragmentCBuilder view(View view) {
      this.view = Preconditions.checkNotNull(view);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.ViewWithFragmentC build() {
      Preconditions.checkBuilderRequirement(view, View.class);
      return new ViewWithFragmentCImpl(singletonCImpl, activityRetainedCImpl, activityCImpl, fragmentCImpl, view);
    }
  }

  private static final class ViewCBuilder implements MindDumpApp_HiltComponents.ViewC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private View view;

    private ViewCBuilder(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
        ActivityCImpl activityCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
    }

    @Override
    public ViewCBuilder view(View view) {
      this.view = Preconditions.checkNotNull(view);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.ViewC build() {
      Preconditions.checkBuilderRequirement(view, View.class);
      return new ViewCImpl(singletonCImpl, activityRetainedCImpl, activityCImpl, view);
    }
  }

  private static final class ViewModelCBuilder implements MindDumpApp_HiltComponents.ViewModelC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private SavedStateHandle savedStateHandle;

    private ViewModelLifecycle viewModelLifecycle;

    private ViewModelCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
    }

    @Override
    public ViewModelCBuilder savedStateHandle(SavedStateHandle handle) {
      this.savedStateHandle = Preconditions.checkNotNull(handle);
      return this;
    }

    @Override
    public ViewModelCBuilder viewModelLifecycle(ViewModelLifecycle viewModelLifecycle) {
      this.viewModelLifecycle = Preconditions.checkNotNull(viewModelLifecycle);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.ViewModelC build() {
      Preconditions.checkBuilderRequirement(savedStateHandle, SavedStateHandle.class);
      Preconditions.checkBuilderRequirement(viewModelLifecycle, ViewModelLifecycle.class);
      return new ViewModelCImpl(singletonCImpl, activityRetainedCImpl, savedStateHandle, viewModelLifecycle);
    }
  }

  private static final class ServiceCBuilder implements MindDumpApp_HiltComponents.ServiceC.Builder {
    private final SingletonCImpl singletonCImpl;

    private Service service;

    private ServiceCBuilder(SingletonCImpl singletonCImpl) {
      this.singletonCImpl = singletonCImpl;
    }

    @Override
    public ServiceCBuilder service(Service service) {
      this.service = Preconditions.checkNotNull(service);
      return this;
    }

    @Override
    public MindDumpApp_HiltComponents.ServiceC build() {
      Preconditions.checkBuilderRequirement(service, Service.class);
      return new ServiceCImpl(singletonCImpl, service);
    }
  }

  private static final class ViewWithFragmentCImpl extends MindDumpApp_HiltComponents.ViewWithFragmentC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final FragmentCImpl fragmentCImpl;

    private final ViewWithFragmentCImpl viewWithFragmentCImpl = this;

    private ViewWithFragmentCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl,
        FragmentCImpl fragmentCImpl, View viewParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
      this.fragmentCImpl = fragmentCImpl;


    }
  }

  private static final class FragmentCImpl extends MindDumpApp_HiltComponents.FragmentC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final FragmentCImpl fragmentCImpl = this;

    private FragmentCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl,
        Fragment fragmentParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;


    }

    @Override
    public DefaultViewModelFactories.InternalFactoryFactory getHiltInternalFactoryFactory() {
      return activityCImpl.getHiltInternalFactoryFactory();
    }

    @Override
    public ViewWithFragmentComponentBuilder viewWithFragmentComponentBuilder() {
      return new ViewWithFragmentCBuilder(singletonCImpl, activityRetainedCImpl, activityCImpl, fragmentCImpl);
    }
  }

  private static final class ViewCImpl extends MindDumpApp_HiltComponents.ViewC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final ViewCImpl viewCImpl = this;

    private ViewCImpl(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
        ActivityCImpl activityCImpl, View viewParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;


    }
  }

  private static final class ActivityCImpl extends MindDumpApp_HiltComponents.ActivityC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl = this;

    private ActivityCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, Activity activityParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;


    }

    @Override
    public void injectMainActivity(MainActivity arg0) {
      injectMainActivity2(arg0);
    }

    @Override
    public void injectShareIngressActivity(ShareIngressActivity arg0) {
    }

    @Override
    public DefaultViewModelFactories.InternalFactoryFactory getHiltInternalFactoryFactory() {
      return DefaultViewModelFactories_InternalFactoryFactory_Factory.newInstance(Collections.<Class<?>, Boolean>emptyMap(), new ViewModelCBuilder(singletonCImpl, activityRetainedCImpl));
    }

    @Override
    public Map<Class<?>, Boolean> getViewModelKeys() {
      return Collections.<Class<?>, Boolean>emptyMap();
    }

    @Override
    public ViewModelComponentBuilder getViewModelComponentBuilder() {
      return new ViewModelCBuilder(singletonCImpl, activityRetainedCImpl);
    }

    @Override
    public FragmentComponentBuilder fragmentComponentBuilder() {
      return new FragmentCBuilder(singletonCImpl, activityRetainedCImpl, activityCImpl);
    }

    @Override
    public ViewComponentBuilder viewComponentBuilder() {
      return new ViewCBuilder(singletonCImpl, activityRetainedCImpl, activityCImpl);
    }

    private MainActivity injectMainActivity2(MainActivity instance) {
      MainActivity_MembersInjector.injectWebBridge(instance, singletonCImpl.mindDumpWebBridgeProvider.get());
      MainActivity_MembersInjector.injectTriggerRouter(instance, singletonCImpl.provideTriggerRouterProvider.get());
      MainActivity_MembersInjector.injectBootRecoveryCoordinator(instance, singletonCImpl.provideBootRecoveryCoordinatorProvider.get());
      return instance;
    }
  }

  private static final class ViewModelCImpl extends MindDumpApp_HiltComponents.ViewModelC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ViewModelCImpl viewModelCImpl = this;

    private ViewModelCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, SavedStateHandle savedStateHandleParam,
        ViewModelLifecycle viewModelLifecycleParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;


    }

    @Override
    public Map<Class<?>, Provider<ViewModel>> getHiltViewModelMap() {
      return Collections.<Class<?>, Provider<ViewModel>>emptyMap();
    }

    @Override
    public Map<Class<?>, Object> getHiltViewModelAssistedMap() {
      return Collections.<Class<?>, Object>emptyMap();
    }
  }

  private static final class ActivityRetainedCImpl extends MindDumpApp_HiltComponents.ActivityRetainedC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl = this;

    private dagger.internal.Provider<ActivityRetainedLifecycle> provideActivityRetainedLifecycleProvider;

    private ActivityRetainedCImpl(SingletonCImpl singletonCImpl,
        SavedStateHandleHolder savedStateHandleHolderParam) {
      this.singletonCImpl = singletonCImpl;

      initialize(savedStateHandleHolderParam);

    }

    @SuppressWarnings("unchecked")
    private void initialize(final SavedStateHandleHolder savedStateHandleHolderParam) {
      this.provideActivityRetainedLifecycleProvider = DoubleCheck.provider(new SwitchingProvider<ActivityRetainedLifecycle>(singletonCImpl, activityRetainedCImpl, 0));
    }

    @Override
    public ActivityComponentBuilder activityComponentBuilder() {
      return new ActivityCBuilder(singletonCImpl, activityRetainedCImpl);
    }

    @Override
    public ActivityRetainedLifecycle getActivityRetainedLifecycle() {
      return provideActivityRetainedLifecycleProvider.get();
    }

    private static final class SwitchingProvider<T> implements dagger.internal.Provider<T> {
      private final SingletonCImpl singletonCImpl;

      private final ActivityRetainedCImpl activityRetainedCImpl;

      private final int id;

      SwitchingProvider(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
          int id) {
        this.singletonCImpl = singletonCImpl;
        this.activityRetainedCImpl = activityRetainedCImpl;
        this.id = id;
      }

      @SuppressWarnings("unchecked")
      @Override
      public T get() {
        switch (id) {
          case 0: // dagger.hilt.android.ActivityRetainedLifecycle 
          return (T) ActivityRetainedComponentManager_LifecycleModule_ProvideActivityRetainedLifecycleFactory.provideActivityRetainedLifecycle();

          default: throw new AssertionError(id);
        }
      }
    }
  }

  private static final class ServiceCImpl extends MindDumpApp_HiltComponents.ServiceC {
    private final SingletonCImpl singletonCImpl;

    private final ServiceCImpl serviceCImpl = this;

    private ServiceCImpl(SingletonCImpl singletonCImpl, Service serviceParam) {
      this.singletonCImpl = singletonCImpl;


    }

    @Override
    public void injectVolumeKeyAccessibilityService(VolumeKeyAccessibilityService arg0) {
    }
  }

  private static final class SingletonCImpl extends MindDumpApp_HiltComponents.SingletonC {
    private final ApplicationContextModule applicationContextModule;

    private final SingletonCImpl singletonCImpl = this;

    private dagger.internal.Provider<MindDumpDatabase> provideDatabaseProvider;

    private dagger.internal.Provider<FlashCapsuleDao> provideFlashCapsuleDaoProvider;

    private dagger.internal.Provider<TodoItemDao> provideTodoItemDaoProvider;

    private dagger.internal.Provider<CapsuleMediaItemDao> provideCapsuleMediaItemDaoProvider;

    private dagger.internal.Provider<PendingRemoteDeletionDao> providePendingRemoteDeletionDaoProvider;

    private dagger.internal.Provider<CapsuleRepository> provideCapsuleRepositoryProvider;

    private dagger.internal.Provider<ReminderDao> provideReminderDaoProvider;

    private dagger.internal.Provider<AccessibilityStatusChecker> provideAccessibilityStatusCheckerProvider;

    private dagger.internal.Provider<BootRecoveryStateStore> provideBootRecoveryStateStoreProvider;

    private dagger.internal.Provider<BootRecoveryCoordinator> provideBootRecoveryCoordinatorProvider;

    private dagger.internal.Provider<TriggerSettingsDao> provideTriggerSettingsDaoProvider;

    private dagger.internal.Provider<TriggerSettingsStore> provideTriggerSettingsStoreProvider;

    private dagger.internal.Provider<SherpaOfflineVoiceCapture> provideSherpaVoiceCaptureProvider;

    private dagger.internal.Provider<MindDumpWebBridge> mindDumpWebBridgeProvider;

    private dagger.internal.Provider<TriggerRouter> provideTriggerRouterProvider;

    private SingletonCImpl(ApplicationContextModule applicationContextModuleParam) {
      this.applicationContextModule = applicationContextModuleParam;
      initialize(applicationContextModuleParam);

    }

    @SuppressWarnings("unchecked")
    private void initialize(final ApplicationContextModule applicationContextModuleParam) {
      this.provideDatabaseProvider = DoubleCheck.provider(new SwitchingProvider<MindDumpDatabase>(singletonCImpl, 2));
      this.provideFlashCapsuleDaoProvider = DoubleCheck.provider(new SwitchingProvider<FlashCapsuleDao>(singletonCImpl, 1));
      this.provideTodoItemDaoProvider = DoubleCheck.provider(new SwitchingProvider<TodoItemDao>(singletonCImpl, 3));
      this.provideCapsuleMediaItemDaoProvider = DoubleCheck.provider(new SwitchingProvider<CapsuleMediaItemDao>(singletonCImpl, 4));
      this.providePendingRemoteDeletionDaoProvider = DoubleCheck.provider(new SwitchingProvider<PendingRemoteDeletionDao>(singletonCImpl, 5));
      this.provideCapsuleRepositoryProvider = DoubleCheck.provider(new SwitchingProvider<CapsuleRepository>(singletonCImpl, 0));
      this.provideReminderDaoProvider = DoubleCheck.provider(new SwitchingProvider<ReminderDao>(singletonCImpl, 6));
      this.provideAccessibilityStatusCheckerProvider = DoubleCheck.provider(new SwitchingProvider<AccessibilityStatusChecker>(singletonCImpl, 8));
      this.provideBootRecoveryStateStoreProvider = DoubleCheck.provider(new SwitchingProvider<BootRecoveryStateStore>(singletonCImpl, 9));
      this.provideBootRecoveryCoordinatorProvider = DoubleCheck.provider(new SwitchingProvider<BootRecoveryCoordinator>(singletonCImpl, 7));
      this.provideTriggerSettingsDaoProvider = DoubleCheck.provider(new SwitchingProvider<TriggerSettingsDao>(singletonCImpl, 12));
      this.provideTriggerSettingsStoreProvider = DoubleCheck.provider(new SwitchingProvider<TriggerSettingsStore>(singletonCImpl, 11));
      this.provideSherpaVoiceCaptureProvider = DoubleCheck.provider(new SwitchingProvider<SherpaOfflineVoiceCapture>(singletonCImpl, 13));
      this.mindDumpWebBridgeProvider = DoubleCheck.provider(new SwitchingProvider<MindDumpWebBridge>(singletonCImpl, 10));
      this.provideTriggerRouterProvider = DoubleCheck.provider(new SwitchingProvider<TriggerRouter>(singletonCImpl, 14));
    }

    @Override
    public void injectMindDumpApp(MindDumpApp mindDumpApp) {
    }

    @Override
    public CapsuleRepository capsuleRepository() {
      return provideCapsuleRepositoryProvider.get();
    }

    @Override
    public void injectBootCompletedReceiver(BootCompletedReceiver arg0) {
      injectBootCompletedReceiver2(arg0);
    }

    @Override
    public void injectCapsuleReminderReceiver(CapsuleReminderReceiver arg0) {
      injectCapsuleReminderReceiver2(arg0);
    }

    @Override
    public Set<Boolean> getDisableFragmentGetContextFix() {
      return Collections.<Boolean>emptySet();
    }

    @Override
    public ActivityRetainedComponentBuilder retainedComponentBuilder() {
      return new ActivityRetainedCBuilder(singletonCImpl);
    }

    @Override
    public ServiceComponentBuilder serviceComponentBuilder() {
      return new ServiceCBuilder(singletonCImpl);
    }

    private BootCompletedReceiver injectBootCompletedReceiver2(BootCompletedReceiver instance) {
      BootCompletedReceiver_MembersInjector.injectReminderDao(instance, provideReminderDaoProvider.get());
      BootCompletedReceiver_MembersInjector.injectBootRecoveryCoordinator(instance, provideBootRecoveryCoordinatorProvider.get());
      return instance;
    }

    private CapsuleReminderReceiver injectCapsuleReminderReceiver2(
        CapsuleReminderReceiver instance2) {
      CapsuleReminderReceiver_MembersInjector.injectReminderDao(instance2, provideReminderDaoProvider.get());
      CapsuleReminderReceiver_MembersInjector.injectCapsuleDao(instance2, provideFlashCapsuleDaoProvider.get());
      return instance2;
    }

    private static final class SwitchingProvider<T> implements dagger.internal.Provider<T> {
      private final SingletonCImpl singletonCImpl;

      private final int id;

      SwitchingProvider(SingletonCImpl singletonCImpl, int id) {
        this.singletonCImpl = singletonCImpl;
        this.id = id;
      }

      @SuppressWarnings("unchecked")
      @Override
      public T get() {
        switch (id) {
          case 0: // com.minddump.core.data.CapsuleRepository 
          return (T) RepositoryModule_ProvideCapsuleRepositoryFactory.provideCapsuleRepository(singletonCImpl.provideFlashCapsuleDaoProvider.get(), singletonCImpl.provideTodoItemDaoProvider.get(), singletonCImpl.provideCapsuleMediaItemDaoProvider.get(), singletonCImpl.providePendingRemoteDeletionDaoProvider.get(), ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 1: // com.minddump.core.data.local.FlashCapsuleDao 
          return (T) DatabaseModule_ProvideFlashCapsuleDaoFactory.provideFlashCapsuleDao(singletonCImpl.provideDatabaseProvider.get());

          case 2: // com.minddump.core.data.local.MindDumpDatabase 
          return (T) DatabaseModule_ProvideDatabaseFactory.provideDatabase(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 3: // com.minddump.core.data.local.TodoItemDao 
          return (T) DatabaseModule_ProvideTodoItemDaoFactory.provideTodoItemDao(singletonCImpl.provideDatabaseProvider.get());

          case 4: // com.minddump.core.data.local.CapsuleMediaItemDao 
          return (T) DatabaseModule_ProvideCapsuleMediaItemDaoFactory.provideCapsuleMediaItemDao(singletonCImpl.provideDatabaseProvider.get());

          case 5: // com.minddump.core.data.local.PendingRemoteDeletionDao 
          return (T) DatabaseModule_ProvidePendingRemoteDeletionDaoFactory.providePendingRemoteDeletionDao(singletonCImpl.provideDatabaseProvider.get());

          case 6: // com.minddump.core.data.local.ReminderDao 
          return (T) DatabaseModule_ProvideReminderDaoFactory.provideReminderDao(singletonCImpl.provideDatabaseProvider.get());

          case 7: // com.minddump.service.a11y.recovery.BootRecoveryCoordinator 
          return (T) AppModule_ProvideBootRecoveryCoordinatorFactory.provideBootRecoveryCoordinator(singletonCImpl.provideAccessibilityStatusCheckerProvider.get(), singletonCImpl.provideBootRecoveryStateStoreProvider.get());

          case 8: // com.minddump.service.settings.AccessibilityStatusChecker 
          return (T) AppModule_ProvideAccessibilityStatusCheckerFactory.provideAccessibilityStatusChecker(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 9: // com.minddump.service.a11y.recovery.BootRecoveryStateStore 
          return (T) AppModule_ProvideBootRecoveryStateStoreFactory.provideBootRecoveryStateStore(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 10: // com.minddump.app.web.MindDumpWebBridge 
          return (T) new MindDumpWebBridge(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.provideCapsuleRepositoryProvider.get(), singletonCImpl.provideTriggerSettingsStoreProvider.get(), singletonCImpl.provideSherpaVoiceCaptureProvider.get());

          case 11: // com.minddump.core.settings.TriggerSettingsStore 
          return (T) SettingsModule_ProvideTriggerSettingsStoreFactory.provideTriggerSettingsStore(singletonCImpl.provideTriggerSettingsDaoProvider.get());

          case 12: // com.minddump.core.data.local.TriggerSettingsDao 
          return (T) DatabaseModule_ProvideTriggerSettingsDaoFactory.provideTriggerSettingsDao(singletonCImpl.provideDatabaseProvider.get());

          case 13: // com.minddump.core.voice.SherpaOfflineVoiceCapture 
          return (T) VoiceModule_ProvideSherpaVoiceCaptureFactory.provideSherpaVoiceCapture(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 14: // com.minddump.core.trigger.domain.TriggerRouter 
          return (T) SettingsModule_ProvideTriggerRouterFactory.provideTriggerRouter();

          default: throw new AssertionError(id);
        }
      }
    }
  }
}
