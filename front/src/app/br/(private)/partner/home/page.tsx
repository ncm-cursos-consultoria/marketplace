"use client";

import {
  Building2,
  Briefcase,
  CheckCircle2,
  Users,
  UserCheck2,
  TrendingUp,
  BookOpen,
  GraduationCap,
  Award,
} from "lucide-react";
import { StatCard } from "../complementary/stat-card";
import { UseUserPartner } from "@/context/user-partner.context";
import { useTranslation } from "react-i18next";

function ProgressRow({ label, percent }: { label: string; percent: number }) {
  const pct = Math.max(0, Math.min(100, Math.round(percent)));
  return (
    <div className="mb-3">
      <div className="mb-1 flex items-center justify-between text-xs">
        <span className="text-neutral-700">{label}</span>
        <span className="font-medium text-neutral-700">{pct}%</span>
      </div>
      <div className="h-2 w-full rounded-full bg-neutral-200">
        <div
          className="h-2 rounded-full bg-blue-600"
          style={{ width: `${pct}%` }}
          role="progressbar"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={pct}
        />
      </div>
    </div>
  );
}


export default function PartnerPanel() {
  const { userPartner } = UseUserPartner()
  const { t } = useTranslation();
  const totalJobOpening = 42;
  const totalJobOpeningFilled = 27;
  const totalEnterprise = 18;
  const totalUserCandidate = 613;
  const totalUserCandidateSelected = 512;
  const totalCourses = 32;
  const totalCourseEnrollments = 486;
  const totalCompletedCourses = 320;

  const courses = [
    {
      id: 1,
      nameKey: "municipality.courses.emotionalIntelligence",
      completed: 96,
    },
    {
      id: 2,
      nameKey: "municipality.courses.excelOffice",
      completed: 80,
    },
    {
      id: 3,
      nameKey: "municipality.courses.professionalCommunication",
      completed: 64,
    },
    {
      id: 4,
      nameKey: "municipality.courses.peopleManagement",
      completed: 48,
    },
    {
      id: 5,
      nameKey: "municipality.courses.leadershipDevelopment",
      completed: 32,
    },
  ];

  const mostCompletedCourses = [...courses]
  .sort((a, b) => b.completed - a.completed)
  .slice(0, 5);

  const maxCompleted = Math.max(
  1,
  ...mostCompletedCourses.map((course) => course.completed)
  );

  const fillRate =
    totalJobOpening > 0
      ? Math.round((totalJobOpeningFilled / totalJobOpening) * 100)
      : 0;

  const hireRate =
    totalUserCandidate > 0
      ? Math.round((totalUserCandidateSelected / totalUserCandidate) * 100)
      : 0;

  const courseCompletionRate =
  totalCourseEnrollments > 0
    ? Math.round((totalCompletedCourses / totalCourseEnrollments) * 100)
    : 0;    

    return (
    <div className="w-full min-w-0 px-4 py-6 sm:px-6">
      <div className="mb-6 flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-semibold">
            {t("municipality.title")}
          </h1>

          <p className="text-sm text-neutral-600">
            {t("municipality.subtitle")}
          </p>
        </div>
      </div>

      {/* Indicadores principais */}
      <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 xl:grid-cols-3">
        <StatCard
          title={t("municipality.indicators.activeCompanies")}
          value={totalEnterprise}
          icon={<Building2 className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.activeCompaniesHelper")}
        />

        <StatCard
          title={t("municipality.indicators.openJobs")}
          value={totalJobOpening}
          icon={<Briefcase className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.openJobsHelper")}
        />

        <StatCard
          title={t("municipality.indicators.filledJobs")}
          value={totalJobOpeningFilled}
          icon={<CheckCircle2 className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.filledJobsHelper")}
          progressPercent={fillRate}
        />

        <StatCard
          title={t("municipality.indicators.registeredCandidates")}
          value={totalUserCandidate}
          icon={<Users className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.registeredCandidatesHelper")}
        />

        <StatCard
          title={t("municipality.indicators.hiredCandidates")}
          value={totalUserCandidateSelected}
          icon={<UserCheck2 className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.hiredCandidatesHelper")}
          progressPercent={hireRate}
        />

        <StatCard
          title={t("municipality.indicators.employabilityRate")}
          value={`${hireRate}%`}
          icon={<TrendingUp className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.employabilityRateHelper")}
        />

        {/* Indicadores de cursos */}
        <StatCard
          title={t("municipality.indicators.availableCourses")}
          value={totalCourses}
          icon={<BookOpen className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.availableCoursesHelper")}
        />

        <StatCard
          title={t("municipality.indicators.courseEnrollments")}
          value={totalCourseEnrollments}
          icon={<GraduationCap className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.courseEnrollmentsHelper")}
        />

        <StatCard
          title={t("municipality.indicators.completedCourses")}
          value={totalCompletedCourses}
          icon={<Award className="h-5 w-5 text-neutral-700" />}
          helper={t("municipality.indicators.completedCoursesHelper")}
          progressPercent={courseCompletionRate}
        />
      </div>

      {/* Informações profissionais */}
      <section className="mt-10">
        <div className="mb-4">
          <h2 className="text-lg font-semibold">
            {t("municipality.professionalInfo.title")}
          </h2>

          <p className="text-sm text-neutral-600">
            {t("municipality.professionalInfo.subtitle")}
          </p>
        </div>

        <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
          {/* Resumo */}
          <div className="rounded-2xl border bg-white p-4 shadow-sm">
            <h3 className="mb-3 text-sm font-medium text-neutral-700">
              {t("municipality.professionalInfo.summary")}
            </h3>

            <div className="mb-3 flex items-center justify-between rounded-xl border bg-neutral-50 px-3 py-2">
              <div>
                <p className="text-xs font-medium text-neutral-600">
                  {t("municipality.professionalInfo.averageHiringTime")}
                </p>

                <p className="text-[11px] text-neutral-500">
                  {t("municipality.professionalInfo.hiringTimeHelper")}
                </p>
              </div>

              <span className="text-sm font-semibold text-neutral-800">
                {t("municipality.professionalInfo.days", {
                  count: 16,
                })}
              </span>
            </div>

            <div className="mb-3 flex items-center justify-between rounded-xl border bg-neutral-50 px-3 py-2">
              <div>
                <p className="text-xs font-medium text-neutral-600">
                  {t("municipality.professionalInfo.averageSalary")}
                </p>

                <p className="text-[11px] text-neutral-500">
                  {t("municipality.professionalInfo.salaryHelper")}
                </p>
              </div>

              <span className="text-sm font-semibold text-neutral-800">
                R$ 5.800
              </span>
            </div>

            <div className="flex items-center justify-between rounded-xl border bg-neutral-50 px-3 py-2">
              <div>
                <p className="text-xs font-medium text-neutral-600">
                  {t("municipality.professionalInfo.predominantSeniority")}
                </p>

                <p className="text-[11px] text-neutral-500">
                  {t("municipality.professionalInfo.seniorityDistribution", {
                    junior: 28,
                    senior: 17,
                  })}
                </p>
              </div>

              <span className="text-sm font-semibold text-neutral-800">
                {t("municipality.professionalInfo.midLevel", {
                  percent: 55,
                })}
              </span>
            </div>
          </div>

          {/* Modelo de trabalho */}
          <div className="rounded-2xl border bg-white p-4 shadow-sm">
            <h3 className="mb-3 text-sm font-medium text-neutral-700">
              {t("municipality.professionalInfo.workModel")}
            </h3>

            <ProgressRow
              label={t("municipality.professionalInfo.hybrid")}
              percent={48}
            />

            <ProgressRow
              label={t("municipality.professionalInfo.onSite")}
              percent={32}
            />

            <ProgressRow
              label={t("municipality.professionalInfo.remote")}
              percent={20}
            />
          </div>

          {/* Setores */}
          <div className="rounded-2xl border bg-white p-4 shadow-sm">
            <h3 className="mb-3 text-sm font-medium text-neutral-700">
              {t("municipality.professionalInfo.topSectors")}
            </h3>

            <ProgressRow
              label={t("municipality.professionalInfo.technology")}
              percent={38}
            />

            <ProgressRow
              label={t("municipality.professionalInfo.administration")}
              percent={22}
            />

            <ProgressRow
              label={t("municipality.professionalInfo.health")}
              percent={14}
            />
          </div>

          {/* Habilidades */}
          <div className="rounded-2xl border bg-white p-4 shadow-sm lg:col-span-3">
            <h3 className="mb-3 text-sm font-medium text-neutral-700">
              {t("municipality.professionalInfo.topSkills")}
            </h3>

            <div className="flex flex-wrap gap-2">
              <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-700">
                TypeScript
              </span>

              <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-700">
                React
              </span>

              <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-700">
                Node.js
              </span>

              <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-700">
                SQL
              </span>

              <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-700">
                {t("municipality.professionalInfo.projectManagement")}
              </span>

              <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-medium text-neutral-700">
                Figma
              </span>
            </div>
          </div>

          {/* Cursos mais realizados */}
          <div className="rounded-2xl border bg-white p-4 shadow-sm lg:col-span-3">
            <div className="mb-4 flex items-center justify-between">
              <div>
                <h3 className="text-sm font-medium text-neutral-700">
                  {t("municipality.courses.title")}
                </h3>

                <p className="mt-1 text-xs text-neutral-500">
                  {t("municipality.courses.subtitle")}
                </p>
              </div>

              <GraduationCap className="h-5 w-5 text-neutral-700" />
            </div>

            {mostCompletedCourses.map((course) => (
              <div key={course.id} className="mb-4">
                <div className="mb-1 flex items-center justify-between gap-2 text-xs">
                  <span className="text-neutral-700">
                    {t(course.nameKey)}
                  </span>

                  <span className="font-medium text-neutral-700">
                    {t("municipality.courses.completions", {
                      count: course.completed,
                    })}
                  </span>
                </div>

                <div className="h-2 w-full rounded-full bg-neutral-200">
                  <div
                    className="h-2 rounded-full bg-blue-600"
                    style={{
                      width: `${(course.completed / maxCompleted) * 100}%`,
                    }}
                  />
                </div>
              </div>
            ))}
          </div>
        </div>
      </section>
    </div>
  );
}  