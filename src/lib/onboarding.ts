export type OnboardingProfile = {
  onboarding_completed: boolean;
} | null;

type OnboardingRouteState = {
  profile: OnboardingProfile | undefined;
  isFetching: boolean;
  isError: boolean;
};

export const getOnboardingRouteState = ({
  profile,
  isFetching,
  isError,
}: OnboardingRouteState): "loading" | "onboarding" | "ready" => {
  // A first lookup paused offline has no data and is not actively fetching.
  if (profile === undefined && (isFetching || !isError)) return "loading";
  // Refetching existing data must not unmount forms when native pickers return.
  if (isFetching) return "ready";
  if (isError) return "ready";
  return profile?.onboarding_completed ? "ready" : "onboarding";
};
