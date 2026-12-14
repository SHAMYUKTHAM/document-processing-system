import { useNavigate } from 'react-router-dom'
import { Reveal } from './Reveal'

export const CTASection = () => {
  const navigate = useNavigate()

  return (
    <section className="py-16 lg:py-20 bg-[#f8fafc]">
      <div className="mx-auto max-w-5xl px-4 sm:px-6 lg:px-8">
        <Reveal>
          <div className="rounded-2xl bg-[#0f172a] px-6 py-12 sm:px-12 sm:py-16 text-center shadow-[0_14px_40px_rgba(15,23,42,0.14)] border border-slate-800">
            <h2 className="text-2xl sm:text-4xl font-bold tracking-tight text-white">
              Ready to Make Document Processing Simpler?
            </h2>
            <p className="mt-3 text-sm sm:text-base text-slate-300 max-w-xl mx-auto">
              Bring your documents and processing workflow together with DocFlow.
            </p>
            <div className="mt-8 flex justify-center">
              <button
                type="button"
                onClick={() => navigate('/register')}
                className="inline-flex items-center gap-2 px-6 py-3 rounded-lg text-sm font-semibold text-white bg-blue-600 hover:bg-blue-500 shadow-xs hover:-translate-y-0.5 transition-all duration-200"
              >
                <span>Get Started</span>
                <i className="bi bi-arrow-right" />
              </button>
            </div>
          </div>
        </Reveal>
      </div>
    </section>
  )
}
