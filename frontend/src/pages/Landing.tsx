import { Navbar } from '../components/landing/Navbar'
import { HeroSection } from '../components/landing/HeroSection'
import { TechnologyStrip } from '../components/landing/TechnologyStrip'
import { FeaturesSection } from '../components/landing/FeaturesSection'
import { HowItWorksSection } from '../components/landing/HowItWorksSection'
import { DashboardPreview } from '../components/landing/DashboardPreview'
import { SecuritySection } from '../components/landing/SecuritySection'
import { CTASection } from '../components/landing/CTASection'
import { Footer } from '../components/landing/Footer'

export const Landing = () => {
  return (
    <div className="min-h-screen bg-white text-[#0f172a] overflow-x-hidden">
      <Navbar />
      <main>
        <HeroSection />
        <TechnologyStrip />
        <FeaturesSection />
        <HowItWorksSection />
        <DashboardPreview />
        <SecuritySection />
        <CTASection />
      </main>
      <Footer />
    </div>
  )
}
