package com.minddump.app;

import com.minddump.app.web.MindDumpWebBridge;
import com.minddump.core.trigger.domain.TriggerRouter;
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator;
import dagger.MembersInjector;
import dagger.internal.DaggerGenerated;
import dagger.internal.InjectedFieldSignature;
import dagger.internal.QualifierMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@QualifierMetadata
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
public final class MainActivity_MembersInjector implements MembersInjector<MainActivity> {
  private final Provider<MindDumpWebBridge> webBridgeProvider;

  private final Provider<TriggerRouter> triggerRouterProvider;

  private final Provider<BootRecoveryCoordinator> bootRecoveryCoordinatorProvider;

  public MainActivity_MembersInjector(Provider<MindDumpWebBridge> webBridgeProvider,
      Provider<TriggerRouter> triggerRouterProvider,
      Provider<BootRecoveryCoordinator> bootRecoveryCoordinatorProvider) {
    this.webBridgeProvider = webBridgeProvider;
    this.triggerRouterProvider = triggerRouterProvider;
    this.bootRecoveryCoordinatorProvider = bootRecoveryCoordinatorProvider;
  }

  public static MembersInjector<MainActivity> create(Provider<MindDumpWebBridge> webBridgeProvider,
      Provider<TriggerRouter> triggerRouterProvider,
      Provider<BootRecoveryCoordinator> bootRecoveryCoordinatorProvider) {
    return new MainActivity_MembersInjector(webBridgeProvider, triggerRouterProvider, bootRecoveryCoordinatorProvider);
  }

  @Override
  public void injectMembers(MainActivity instance) {
    injectWebBridge(instance, webBridgeProvider.get());
    injectTriggerRouter(instance, triggerRouterProvider.get());
    injectBootRecoveryCoordinator(instance, bootRecoveryCoordinatorProvider.get());
  }

  @InjectedFieldSignature("com.minddump.app.MainActivity.webBridge")
  public static void injectWebBridge(MainActivity instance, MindDumpWebBridge webBridge) {
    instance.webBridge = webBridge;
  }

  @InjectedFieldSignature("com.minddump.app.MainActivity.triggerRouter")
  public static void injectTriggerRouter(MainActivity instance, TriggerRouter triggerRouter) {
    instance.triggerRouter = triggerRouter;
  }

  @InjectedFieldSignature("com.minddump.app.MainActivity.bootRecoveryCoordinator")
  public static void injectBootRecoveryCoordinator(MainActivity instance,
      BootRecoveryCoordinator bootRecoveryCoordinator) {
    instance.bootRecoveryCoordinator = bootRecoveryCoordinator;
  }
}
