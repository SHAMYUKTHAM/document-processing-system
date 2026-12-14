import { useNavigate } from 'react-router-dom'
import { DocFlowLogo } from './DocFlowLogo'

const techItems = ['React', 'Java', 'Spring Boot', 'AWS S3', 'AWS Textract', 'PostgreSQL']

export const Footer = () => {
  const navigate = useNavigate()

  const scrollTo = (id: string) => {
    if (id === 'home') {
      window.scrollTo({ top: 0, behavior: 'smooth' })
      return
    }
    const target = document.getElementById(id)
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  }

  return (
    <footer className="bg-white border-t border-slate-200">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8 py-12 lg:py-14">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-8">
          {/* Product */}
          <div className="space-y-3">
            <DocFlowLogo />
            <p className="text-sm text-slate-600 leading-relaxed">
              A smarter workspace for document upload, processing, extraction, and management.
            </p>
          </div>

          {/* Navigation */}
          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-[#0f172a]">
              Navigation
            </h3>
            <ul className="mt-3 space-y-2 text-sm text-slate-600">
              <li>
                <button
                  type="button"
                  onClick={() => scrollTo('home')}
                  className="hover:text-blue-600 transition-colors"
                >
                  Home
                </button>
              </li>
              <li>
                <button
                  type="button"
                  onClick={() => scrollTo('features')}
                  className="hover:text-blue-600 transition-colors"
                >
                  Features
                </button>
              </li>
              <li>
                <button
                  type="button"
                  onClick={() => scrollTo('how-it-works')}
                  className="hover:text-blue-600 transition-colors"
                >
                  How It Works
                </button>
              </li>
              <li>
                <button
                  type="button"
                  onClick={() => scrollTo('about')}
                  className="hover:text-blue-600 transition-colors"
                >
                  About
                </button>
              </li>
            </ul>
          </div>

          {/* Product Access */}
          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-[#0f172a]">
              Product Access
            </h3>
            <ul className="mt-3 space-y-2 text-sm text-slate-600">
              <li>
                <button
                  type="button"
                  onClick={() => navigate('/login')}
                  className="hover:text-blue-600 transition-colors"
                >
                  Sign In
                </button>
              </li>
              <li>
                <button
                  type="button"
                  onClick={() => navigate('/register')}
                  className="hover:text-blue-600 transition-colors"
                >
                  Get Started
                </button>
              </li>
            </ul>
          </div>

          {/* Technology */}
          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-[#0f172a]">
              Technology
            </h3>
            <ul className="mt-3 flex flex-wrap gap-2">
              {techItems.map((tech) => (
                <li
                  key={tech}
                  className="rounded-md border border-slate-200 bg-slate-50 px-2.5 py-1 text-xs font-medium text-slate-600"
                >
                  {tech}
                </li>
              ))}
            </ul>
          </div>
        </div>

        <div className="mt-10 pt-6 border-t border-slate-200/80 flex flex-col sm:flex-row items-center justify-between gap-2 text-xs text-slate-500">
          <p>© 2026 DocFlow. All rights reserved.</p>
          <p>Intelligent Document Processing Platform</p>
        </div>
      </div>
    </footer>
  )
}
