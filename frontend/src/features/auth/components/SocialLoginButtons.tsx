import { useEffect, useState } from 'react'
import { authService } from '../services/authService'

type ProviderState = { google: boolean; facebook: boolean }

export default function SocialLoginButtons() {
    const [providers, setProviders] = useState<ProviderState>({ google: false, facebook: false })
    const [loaded, setLoaded] = useState(false)

    useEffect(() => {
        let active = true
        authService.oauthProviders()
            .then(result => {
                if (active) setProviders(result)
            })
            .catch(() => {
                if (active) setProviders({ google: false, facebook: false })
            })
            .finally(() => {
                if (active) setLoaded(true)
            })
        return () => { active = false }
    }, [])

    function start(provider: 'google' | 'facebook') {
        window.location.assign(`/oauth2/authorization/${provider}`)
    }

    return (
        <>
            <div className="ss-divider"><span>OR CONTINUE WITH</span></div>
            <div className="ss-social-grid">
                <button type="button" className="ss-social-button"
                    disabled={!loaded || !providers.google}
                    onClick={() => start('google')}
                    title={providers.google ? 'Continue with Google' : 'Google sign-in is not configured yet'}>
                    <b className="ss-google-mark">G</b> Google
                    {!providers.google && <small>{loaded ? 'Not configured' : 'Checking'}</small>}
                </button>
                <button type="button" className="ss-social-button"
                    disabled={!loaded || !providers.facebook}
                    onClick={() => start('facebook')}
                    title={providers.facebook ? 'Continue with Facebook' : 'Facebook sign-in is not configured yet'}>
                    <b className="ss-facebook-mark">f</b> Facebook
                    {!providers.facebook && <small>{loaded ? 'Not configured' : 'Checking'}</small>}
                </button>
            </div>
        </>
    )
}
