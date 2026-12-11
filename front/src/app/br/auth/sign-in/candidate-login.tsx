"use client";

import { useState } from "react";
import { Eye, EyeOff } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useLogin } from "@/hooks/forms/login-user";
import Link from "next/link";
import { LinkedInButton } from "@/components/auth/linkedin-login-button";
import { useTranslation } from "react-i18next";

export function CandidateLogin() {
  const { t } = useTranslation();

  const [showPassword, setShowPassword] = useState(false);
  const { form, isPending, onSubmit } = useLogin();

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = form;

  return (
    <div className="w-full">
      <form
        className="flex flex-col gap-6 w-full"
        onSubmit={handleSubmit(onSubmit)}
      >
        {/* Campo de e-mail */}
        <div className="flex flex-col gap-1">
          <Label htmlFor="candidate-email">
            {t("login.personalEmail")}
          </Label>

          <Input
            id="candidate-email"
            type="email"
            className="border border-neutral-300 w-full"
            placeholder={t("login.emailPlaceholder")}
            autoComplete="email"
            aria-invalid={!!errors.email}
            {...register("email")}
          />

          {errors.email && (
            <span className="text-sm text-red-600">
              {errors.email.message as string}
            </span>
          )}
        </div>

        {/* Campo de senha */}
        <div className="flex flex-col gap-1">
          <Label htmlFor="candidate-password">
            {t("login.password")}
          </Label>

          <div className="relative">
            <Input
              id="candidate-password"
              type={showPassword ? "text" : "password"}
              className="border border-neutral-300 w-full pr-10"
              placeholder={t("login.passwordPlaceholder")}
              autoComplete="current-password"
              aria-invalid={!!errors.password}
              {...register("password")}
            />

            <button
              type="button"
              onClick={() => setShowPassword(!showPassword)}
              aria-label={
                showPassword
                  ? t("login.hidePassword")
                  : t("login.showPassword")
              }
              className="absolute right-3 top-1/2 -translate-y-1/2 text-neutral-500 hover:text-neutral-700 transition-colors"
            >
              {showPassword ? (
                <EyeOff className="h-5 w-5" />
              ) : (
                <Eye className="h-5 w-5" />
              )}
            </button>
          </div>

          {errors.password && (
            <span className="text-sm text-red-600">
              {errors.password.message as string}
            </span>
          )}

          {/* Recuperação de senha */}
          <div className="flex justify-end -mt-2">
            <Button
              variant="link"
              asChild
              className="p-0 h-auto text-sm text-blue-600"
            >
              <Link href="/br/auth/forgot-password">
                {t("login.forgotPasswordQuestion")}
              </Link>
            </Button>
          </div>
        </div>

        <div className="flex flex-col gap-4 items-center">
          {errors.root && (
            <p className="text-sm font-medium text-red-600 text-center">
              {errors.root.message}
            </p>
          )}

          {/* Botão de login */}
          <Button
            className="bg-green-600 w-full py-3 text-white font-semibold rounded-md hover:bg-green-700 transition cursor-pointer"
            type="submit"
            disabled={isPending}
          >
            {isPending
              ? t("common.loading")
              : t("login.title")}
          </Button>

          {/* Separador */}
          <div className="w-full flex items-center gap-2">
            <div className="h-[1px] bg-gray-200 flex-1"></div>

            <span className="text-xs font-semibold text-gray-400 uppercase">
              {t("login.or")}
            </span>

            <div className="h-[1px] bg-gray-200 flex-1"></div>
          </div>

          <LinkedInButton />
        </div>
      </form>
    </div>
  );
}