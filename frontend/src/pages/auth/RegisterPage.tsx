import { zodResolver } from "@hookform/resolvers/zod";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { z } from "zod";
import { ErrorAlert } from "@/components/common/AsyncState";
import { StorefrontLayout } from "@/components/layout/StorefrontLayout";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";

const registerSchema = z.object({
  fullName: z.string().min(2, "Full name is required").max(150),
  email: z.string().email("Enter a valid email address"),
  phone: z.string().max(30).optional(),
  password: z.string().min(8, "Password must be at least 8 characters").max(100),
});

type RegisterFormValues = z.infer<typeof registerSchema>;

export function RegisterPage() {
  const { register: registerUser } = useAuth();
  const { toast } = useToast();
  const navigate = useNavigate();
  const [submitError, setSubmitError] = useState<unknown>(null);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
  });

  const onSubmit = async (values: RegisterFormValues) => {
    setSubmitError(null);
    try {
      await registerUser({
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
        phone: values.phone?.trim() || undefined,
      });
      toast({ title: "Account created!", description: "Welcome to CommerceAdda.", variant: "success" });
      navigate("/", { replace: true });
    } catch (err) {
      setSubmitError(err);
    }
  };

  return (
    <StorefrontLayout>
      <div className="mx-auto max-w-md py-10">
        <Card>
          <CardHeader>
            <CardTitle className="text-xl">Create your CommerceAdda account</CardTitle>
            <CardDescription>Shop across verified sellers or apply to open your store.</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {Boolean(submitError) && <ErrorAlert error={submitError} />}
            <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
              <div className="space-y-1.5">
                <Label htmlFor="reg-name">Full Name</Label>
                <Input id="reg-name" aria-invalid={Boolean(errors.fullName)} {...register("fullName")} />
                {errors.fullName && <p className="text-xs text-destructive">{errors.fullName.message}</p>}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-email">Email</Label>
                <Input id="reg-email" type="email" aria-invalid={Boolean(errors.email)} {...register("email")} />
                {errors.email && <p className="text-xs text-destructive">{errors.email.message}</p>}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-phone">Phone (optional)</Label>
                <Input id="reg-phone" placeholder="+919876543210" {...register("phone")} />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-password">Password</Label>
                <Input id="reg-password" type="password" aria-invalid={Boolean(errors.password)} {...register("password")} />
                {errors.password && <p className="text-xs text-destructive">{errors.password.message}</p>}
              </div>

              <Button type="submit" className="w-full" disabled={isSubmitting}>
                {isSubmitting ? "Creating account..." : "Create Account"}
              </Button>
            </form>

            <p className="text-center text-sm text-muted-foreground">
              Already registered?{" "}
              <Link to="/login" className="font-medium text-primary hover:underline">
                Sign in
              </Link>
            </p>
          </CardContent>
        </Card>
      </div>
    </StorefrontLayout>
  );
}
