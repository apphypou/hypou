-- The validator reads the private runtime origin, never grants that table to clients.
ALTER FUNCTION public.validate_profile_fields() SECURITY DEFINER;
